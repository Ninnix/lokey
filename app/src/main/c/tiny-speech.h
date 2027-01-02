#include <tinyasr.h>
#include <tinylid.h>

// Protected by speech_mutex. Keep TinyLID and at most one recognizer resident.
static struct {
    TinylidModel *lid;
    tinyasr_models *model;
    char directory[PATH_MAX],languages[512],*mapping,*pack;
    char *codes[96],*packs[96];
    int count,threads,beam;
    bool stream;
} tiny;

static void tiny_close(void) {
    tinyasr_free(tiny.model);
    tinylid_free(tiny.lid);
    free(tiny.mapping);
    memset(&tiny,0,sizeof(tiny));
}

static uint8_t *tiny_read(const char *path,size_t *size) {
    FILE *f=fopen(path,"rb");
    if(!f) return NULL;
    fseek(f,0,SEEK_END);
    long n=ftell(f);
    rewind(f);
    uint8_t *data=n>0 && n<=8*1024*1024?malloc(n):NULL;
    if(data && fread(data,1,n,f)!=(size_t)n) { free(data);data=NULL; }
    fclose(f);
    *size=n;
    return data;
}

static bool tiny_select(const char *code) {
    int i=0;
    // TinyLID returns ku-Kurmanji or ku-Sorani for the shared Kurdish pack.
    const char *base=!strncmp(code,"ku-",3)?"ku":code;
    while(i<tiny.count && strcmp(tiny.codes[i],base)) i++;
    if(i==tiny.count) return false;
    char *pack=tiny.packs[i];
    if(!tiny.model || strcmp(tiny.pack,pack)) {
        char asr[PATH_MAX],vad[PATH_MAX];
        snprintf(asr,sizeof(asr),"%s%s.tzf",tiny.directory,pack);
        snprintf(vad,sizeof(vad),"%ssilero_vad.onnx",tiny.directory);
        tinyasr_free(tiny.model);
        tiny.model=tinyasr_load_file(asr,vad,NULL,0);
        if(!tiny.model) return false;
        tinyasr_set_threads(tiny.model,tiny.threads);
        tiny.pack=pack;
    }
    return true;
}

// The app supplies only enabled languages, e.g. en=en-es-it-pt,it=en-es-it-pt.
static bool tiny_open(const char *path,const char *mapping) {
    if(tinyasr_version()!=10 || !mapping || !*mapping) return false;
    const char *slash=strrchr(path,'/');
    size_t dir=slash?(size_t)(slash-path)+1:0;
    if(dir+64>=sizeof(tiny.directory)) return false;
    memcpy(tiny.directory,path,dir);
    tiny.threads=2;tiny.beam=4;
#ifdef LOKEY_SPEECH_PROBE
    if(getenv("LOKEY_TINY_THREADS")) tiny.threads=atoi(getenv("LOKEY_TINY_THREADS"));
    if(getenv("LOKEY_TINY_BEAM")) tiny.beam=atoi(getenv("LOKEY_TINY_BEAM"));
    tiny.stream=getenv("LOKEY_TINY_STREAM") && atoi(getenv("LOKEY_TINY_STREAM"));
#endif
    tiny.mapping=strdup(mapping);
    if(!tiny.mapping) return false;
    char *rest=tiny.mapping,*pair;
    while((pair=strsep(&rest,","))) {
        char *code=strsep(&pair,"=");
        if(!pair || !*pair || !*code || tiny.count>=96 || strlen(pair)>48 ||
           strspn(pair,"abcdefghijklmnopqrstuvwxyz-")!=strlen(pair) ||
           strspn(code,"abcdefghijklmnopqrstuvwxyz")!=strlen(code) ||
           strlen(tiny.languages)+strlen(code)+2>sizeof(tiny.languages)) return false;
        if(tiny.count) strcat(tiny.languages,",");
        strcat(tiny.languages,code);
        tiny.codes[tiny.count]=code;
        tiny.packs[tiny.count++]=pair;
    }
    size_t n;
    uint8_t *data=tiny_read(path,&n);
    if(!data) return false;
    tiny.lid=tinylid_load(data,n);
    free(data);
    if(!tiny.lid) return false;
    tinylid_set_threads(tiny.lid,tiny.threads);
    char vad[PATH_MAX];
    snprintf(vad,sizeof(vad),"%ssilero_vad.onnx",tiny.directory);
    data=tiny_read(vad,&n);
    if(!data) return false;
    int error=tinylid_set_vad(tiny.lid,data,n);
    free(data);
    return !error && tiny_select(tiny.codes[0]);
}

struct transcript { char *text;size_t used,capacity; };

// v10 emits UTF-8 words, escaping quotes, backslashes, newlines and ASCII controls.
// Read each result before the next API call invalidates it. "join" suppresses a space.
static bool tiny_words(struct transcript *out,const char *json) {
    if(!json || *json!='[') return false;
    const char *p=json+1;
    while(*p!=']') {
        if(strncmp(p,"{\"text\":\"",9)) return false;
        p+=9;
        size_t start=out->used;
        if(start) out->text[out->used++]=' ';
        while(*p && *p!='"') {
            char c=*p++;
            if(c=='\\') {
                c=*p++;
                if(c=='n') c='\n';
                else if(c=='u' && !strncmp(p,"00",2) && isxdigit(p[2]) && isxdigit(p[3])) {
                    char hex[]={p[2],p[3],0};
                    c=(char)strtol(hex,NULL,16);p+=4;
                } else if(c!='"' && c!='\\') return false;
            }
            out->text[out->used++]=c;
        }
        if(!*p) return false;
        const char *end=strchr(p,'}');
        if(!end) return false;
        if(start && end-p>=11 && !strncmp(end-11,"\"join\":true",11)) {
            out->used--;
            memmove(out->text+start,out->text+start+1,out->used-start);
        }
        p=end+1;
        if(*p==',') p++;
    }
    out->text[out->used]=0;
    return true;
}

static bool tiny_append(struct transcript *out,const char *json) {
    if(!json) return false;
    size_t need=out->used+strlen(json)+1;
    if(need>out->capacity) {
        char *text=realloc(out->text,need*2);
        if(!text) return false;
        out->text=text;out->capacity=need*2;
    }
    if(!tiny.stream) return tiny_words(out,json);
    const char commit[]="{\"type\":\"commit\",\"words\":";
    while((json=strstr(json,commit))) {
        json+=sizeof(commit)-1;
        if(!tiny_words(out,json)) return false;
    }
    return true;
}

#ifdef LOKEY_SPEECH_PROBE
static double lid_ms,first_ms,finish_ms;
static int first_samples;
#endif

static char *tiny_transcribe(const float *pcm,int n) {
    char lang[32];
#ifdef LOKEY_SPEECH_PROBE
    double start=milliseconds(),finish=0;
#endif
    int speech=tinylid_detect(tiny.lid,pcm,n,tiny.languages,lang,sizeof(lang),NULL);
#ifdef LOKEY_SPEECH_PROBE
    lid_ms=milliseconds()-start;
#endif
    if(!speech) return strdup("");
    if(speech<0 || abort_speech(NULL) || !tiny_select(lang)) return NULL;
#ifdef LOKEY_SPEECH_PROBE
    snprintf(detected,sizeof(detected),"%s",lang);
#endif
    struct transcript out={strdup(""),0,1};
    if(!out.text) return NULL;
    tinyasr_session *s=NULL;
    tinyasr_file *f=NULL;
    if(tiny.stream) s=tinyasr_session_new(tiny.model,lang,NULL,tiny.beam,0,NULL,0);
    else f=tinyasr_file_new(tiny.model,lang,tiny.beam,NULL,0);
    bool ok=s || f;
    int step=s?(int)tinyasr_chunk_ms(tiny.model)*16:16000;
    for(int i=0;ok && !abort_speech(NULL);) {
        int count=n-i<step?n-i:step;
        if(s) {
#ifdef LOKEY_SPEECH_PROBE
            if(!count) finish=milliseconds();
#endif
            const char *events=count?tinyasr_session_push(s,pcm+i,count):tinyasr_session_finish(s);
            ok=tiny_append(&out,events);
#ifdef LOKEY_SPEECH_PROBE
            if(count && !first_samples && events && strstr(events,"\"text\":")) {
                first_samples=i+count;
                first_ms=milliseconds()-start;
            }
            if(!count) finish_ms=milliseconds()-finish;
#endif
        } else {
            if(count) tinyasr_file_push(f,pcm+i,count);
            else tinyasr_file_finish(f);
            const char *words;
            while(ok && !abort_speech(NULL) && (words=tinyasr_file_next(f))) ok=tiny_append(&out,words);
        }
        if(!count) break;
        i+=count;
    }
    tinyasr_session_free(s);
    tinyasr_file_free(f);
    if(!ok || abort_speech(NULL)) { free(out.text);return NULL; }
    return out.text;
}
