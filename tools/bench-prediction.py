#!/usr/bin/env python3
"""Replay Lokey's native word search or summarize saved phone results."""
import argparse
import gzip
import hashlib
import json
import random
import re
import statistics
import subprocess
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FIXTURE = ROOT / 'app/src/androidTest/assets/phrase-replies.txt'
PROBE = ROOT / '.local/native-probes/hexagon-keyboard-bench'


def trials():
    for line, reply in enumerate(FIXTURE.read_text().splitlines()):
        language, _, sentence = reply.split('|')
        words = sentence.split()
        for i, target in enumerate(words[1:], 1):
            context = ' '.join(words[:i]) + ' '
            yield line, language, context, '', target
            if len(target) >= 4:
                yield line, language, context, target[:2], target


def treebank_trials(directory, hashes):
    sources = json.loads((ROOT / 'app/src/main/assets/context/sources.json').read_text())
    pattern = re.compile(r"[^\W\d_]+(?:['’][^\W\d_]+)*")
    line = 0
    for source in sources['sources']:
        lang = source['treebank'].split('-')[0]
        path = directory / (source['code'] + '-test.conllu')
        hashes[path.name] = digest(path)
        candidates = []
        for item in path.read_text().splitlines():
            if not item.startswith('# text = '):
                continue
            text = item[9:]
            words = list(pattern.finditer(text))
            choices = [m for m in words[3:] if m.start() <= 192 and
                       text[m.start()-1] == ' ' and '|' not in text[:m.start()]]
            if choices:
                candidates.append(choices)
        rng = random.Random(842)
        for choices in rng.sample(candidates, 80):
            word = rng.choice(choices)
            context, target = word.string[:word.start()], word.group()
            yield line, lang, context, '', target
            if len(target) >= 4:
                yield line, lang, context, target[:2], target
            line += 1


def digest(path):
    with path.open('rb') as f:
        return hashlib.file_digest(f, 'sha256').hexdigest()


def parallel_sentences(path, code):
    for block in path.read_text().strip().split('\n\n'):
        lines = block.splitlines()
        sid = next(l.split(' = ')[1] for l in lines if l.startswith('# parallel_id = '))
        text = next(l[9:] for l in lines if l.startswith('# text = '))
        if code in ('zh', 'ja', 'th'):
            # Keep the annotated boundaries, including adjacent words.
            forms = [l.split('\t')[1] for l in lines if l and l[0].isdigit()]
            pos = 0
            spans = []
            for form in forms:
                while text[pos:pos+1] == ' ':
                    pos += 1
                if not text.startswith(form, pos):
                    raise ValueError((path, sid))
                spans.append((pos, form))
                pos += len(form)
            if pos != len(text):
                raise ValueError((path, sid))
        else:
            # Retain attached Korean particles and Devanagari vowel signs.
            pattern = r'[\u0900-\u0963]+' if code == 'hi' else r'[^\W\d_]+'
            spans = [(m.start(), m.group()) for m in re.finditer(pattern, text)]
        choices = []
        for pos, word in spans[3:]:
            if not 3 <= pos <= 192 or '|' in text or not word[0].isalpha():
                continue
            if not all(c.isalpha() or unicodedata.category(c).startswith('M') for c in word):
                continue
            if code in ('ko', 'hi', 'id') and text[pos-1] != ' ':
                continue
            if code != 'id' and word.isascii():
                continue
            choices.append((text[:pos], word, text[pos:]))
        if choices:
            yield sid, choices


def parallel_trials(directory, hashes):
    labels = dict(zh='Chinese-Traditional', ja='Japanese', ko='Korean',
                  hi='Hindi', th='Thai', id='Indonesian')
    banks = {}
    for code in labels:
        path = directory / (code + '.conllu')
        hashes[path.name] = digest(path)
        banks[code] = dict(parallel_sentences(path, code))
    rng = random.Random(842)
    shared = sorted(set.intersection(*(set(bank) for bank in banks.values())))
    samples = [{lang: rng.choice(banks[code][sid]) for code, lang in labels.items()}
               for sid in rng.sample(shared, 120)]
    # Convert the visible context independently to avoid looking ahead.
    raw = ''.join(v + '\n' for s in samples for v in s['Chinese-Traditional'])
    simple = subprocess.check_output(['opencc', '-c', 't2s.json'], input=raw.encode())
    hashes['simplified'] = hashlib.sha256(simple).hexdigest()
    lines = iter(simple.decode().splitlines())
    for i, sample in enumerate(samples):
        sample['Chinese-Simplified'] = next(lines), next(lines), next(lines)
        for lang in rng.sample(list(sample), len(sample)):
            context, word, suffix = sample[lang]
            assert suffix.startswith(word)
            yield i, lang, context, '', word, suffix
            n = 2 if lang in ('Indonesian', 'Hindi', 'Thai') else 1
            while n < len(word) and (unicodedata.category(word[n]).startswith('M')
                                     or word[n-1] == '\u094d'):
                n += 1
            if n < len(word):
                yield i, lang, context, word[:n], word, suffix


def measure(args):
    def adb(*command, **kwargs):
        return subprocess.run([args.adb, '-s', args.serial, *command],
                              check=True, stdout=subprocess.PIPE, **kwargs).stdout

    requests = []
    previous = None
    hashes = {}
    if args.pud:
        sample = list(parallel_trials(args.pud, hashes))
        cases = [row[:5] for row in sample]
    else:
        cases = list(treebank_trials(args.ud, hashes) if args.ud else trials())
    for line, language, context, prefix, _ in cases:
        if (line, language) != previous:
            requests.append('')
            previous = line, language
        prompt = 'Chinese' if language.startswith('Chinese-') else language
        requests.append('|'.join((prompt, context, prefix)))
    data = ('\n'.join(requests) + '\n').encode()
    model = args.model
    info = dict(model=model.name, bytes=model.stat().st_size, sha256=digest(model),
                fixture=hashes or digest(FIXTURE), probe=digest(PROBE),
                phone=adb('shell', 'getprop ro.product.model').decode().strip())
    remote = adb('shell', 'mktemp -d /data/local/tmp/lokey-predict.XXXXXX').decode().strip()
    if not remote.startswith('/data/local/tmp/lokey-predict.') or not remote.split('.')[-1].isalnum():
        raise ValueError(remote)
    try:
        adb('push', str(PROBE), remote + '/probe')
        adb('push', str(model), remote + '/model.gguf')
        adb('shell', 'chmod 700', remote + '/probe')
        with args.output.with_suffix('.log').open('wb') as log:
            raw = adb('shell', '-T', remote + '/probe', remote + '/model.gguf',
                      'cpu', '--replay', input=data, stderr=log)
    finally:
        adb('shell', 'rm -f', remote + '/probe', remote + '/model.gguf')
        adb('shell', 'rmdir', remote)
    header, *rows = map(json.loads, raw.splitlines())
    info['device'], info['load_ms'] = header
    if len(rows) != len(cases) or info['device'] != 'CPU':
        raise ValueError('incomplete CPU replay')
    if args.pud:
        # A longer suggestion can continue the sentence past a UD boundary.
        info['continuation'] = [
            next((i for i, w in enumerate(words, 1)
                  if w.startswith(target) and suffix.startswith(w)), 0)
            for (*_, target, suffix), (ms, *words) in zip(sample, rows)]
    if args.ud or args.pud:
        # Retain ranks only so re-scoring needs no copy of the treebanks.
        rows = [[line, lang, bool(prefix), ms, len(words),
                 words.index(target)+1 if target in words else 0]
                for (line, lang, _, prefix, target), (ms, *words) in zip(cases, rows)]
    with gzip.open(args.output, 'wt') as f:
        json.dump(dict(info, rows=rows), f, ensure_ascii=False, separators=(',', ':'))


def scored(result):
    if isinstance(result['fixture'], dict):
        yield from result['rows']
        return
    if result['fixture'] != digest(FIXTURE):
        raise ValueError('fixture changed')
    # Keep each translated triple together for paired resampling.
    for (line, lang, _, prefix, target), (ms, *words) in zip(trials(), result['rows'], strict=True):
        rank = words.index(target)+1 if target in words else 0
        yield line // 3, lang, bool(prefix), ms, len(words), rank


def summarize(path, reference=None, continuation=False):
    with gzip.open(path, 'rt') as f:
        result = json.load(f)
    if reference and reference != result['fixture']:
        raise ValueError('cannot pair different fixtures')
    if continuation and 'continuation' not in result:
        raise ValueError('--continuation requires PUD results')
    print(result['model'], result['bytes'], result['phone'], result['device'])
    groups = {}
    counts = {}
    for i, (cluster, lang, prefix, ms, size, rank) in enumerate(scored(result)):
        if continuation:
            rank = result['continuation'][i]
        kind = 'prefix' if prefix else 'next'
        hit = 0 < rank <= 3
        for group in (kind, kind + '-' + lang):
            groups.setdefault(group, []).append((rank == 1, hit, size == 0, ms))
        counts.setdefault(kind, {}).setdefault(cluster, []).append(hit)
    for group, rows in groups.items():
        first, three, empty, times = zip(*rows)
        print(f'{group:16} {len(rows):3} top1 {sum(first):3} top3 {sum(three):3}'
              f' empty {sum(empty):3} median {statistics.median(times):.1f} ms'
              f' p95 {statistics.quantiles(times, n=20, method="inclusive")[18]:.1f} ms')
    return result['fixture'], counts


def compare(before, after):
    rng = random.Random(42)
    for kind in before:
        pairs = [(sum(after[kind][k]) - sum(group), len(group))
                 for k, group in before[kind].items()]
        deltas = []
        for _ in range(10000):
            sample = rng.choices(pairs, k=len(pairs))
            diff, n = map(sum, zip(*sample))
            deltas.append(100 * diff / n)
        deltas.sort()
        diff, n = map(sum, zip(*pairs))
        print(f'{kind} top3 vs first file {100*diff/n:+.1f} pp'
              f' (95% paired bootstrap {deltas[249]:+.1f} to {deltas[9749]:+.1f})')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('results', nargs='*', type=Path)
    parser.add_argument('--serial')
    parser.add_argument('--adb', default=str(Path.home() / 'Android/Sdk/platform-tools/adb'))
    parser.add_argument('--model', type=Path)
    parser.add_argument('--output', type=Path)
    corpus = parser.add_mutually_exclusive_group()
    corpus.add_argument('--ud', type=Path, help='replay seven local UD test sets instead of replies')
    corpus.add_argument('--pud', type=Path, help='replay aligned Asian PUD sentences')
    parser.add_argument('--sentences', type=int, help='print this many PUD sentence groups for text-loss')
    parser.add_argument('--continuation', action='store_true',
                        help='also accept longer PUD suggestions matching the text')
    args = parser.parse_args()
    if args.sentences is not None:
        if not args.pud or not 1 <= args.sentences <= 120:
            parser.error('--sentences needs --pud and a count from 1 to 120')
        for i, lang, context, prefix, _, suffix in parallel_trials(args.pud, {}):
            if not prefix and i < args.sentences:
                print(i, lang, context + suffix, sep='\t')
        raise SystemExit
    if args.model:
        if not args.output or not args.serial:
            parser.error('--model needs --output and --serial')
        measure(args)
        args.results.append(args.output)
    if not args.results:
        parser.error('specify --model or saved .json.gz files')
    fixture, baseline = summarize(args.results[0], continuation=args.continuation)
    for path in args.results[1:]:
        compare(baseline, summarize(path, fixture, args.continuation)[1])
