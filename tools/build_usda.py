"""Build the offline USDA barcode asset from a FoodData Central branded CSV zip."""
import csv, gzip, io, struct, sys, zipfile
from collections import Counter
from pathlib import Path

def rows(archive, name):
    path = next(p for p in archive.namelist() if p.endswith('/' + name + '.csv'))
    with archive.open(path) as raw:
        reader = csv.reader(io.TextIOWrapper(raw, encoding='utf-8-sig', newline=''))
        next(reader)
        yield from reader

def clean(text):
    return ' '.join(text.split())[:160]

def build(archive):
    products = {}
    for row in rows(archive, 'branded_food'):
        code = row[4].strip()
        if row[16] or len(code) not in (8,12,13,14) or not code.isascii() or not code.isdigit():
            continue
        key = code.zfill(14)
        if len(set(code)) == 1 or sum(int(c)*(1 if i%2 == 0 else 3) for i,c in enumerate(code[::-1])) % 10:
            continue
        item = (row[13], int(row[0]), clean(row[2] or row[1]), row[15], row[7] if row[8].lower() == 'g' else '')
        if key not in products or item > products[key]:
            products[key] = item
    by_id = {v[1]: [k, v[2], v[3], v[4], '', '', '', '', ''] for k,v in products.items()}
    del products
    for row in rows(archive, 'food'):
        item = by_id.get(int(row[0]))
        if item:
            item[4] = clean(row[2])
    nutrients = {'1008':5, '1003':6, '1005':7, '1004':8}
    for row in rows(archive, 'food_nutrient'):
        pos = nutrients.get(row[2])
        if pos and int(row[1]) in by_id:
            by_id[int(row[1])][pos] = row[3]
    buckets = [bytearray() for _ in range(1000)]
    markets = Counter()
    for item in sorted(by_id.values()):
        if not item[4]:
            continue
        markets[item[2]] += 1
        buckets[int(item[0][-3:])].extend(('\t'.join(item)+'\n').encode())
    print(sum(markets.values()), markets.most_common(15))
    blocks = [gzip.compress(b, compresslevel=6, mtime=0) for b in buckets]
    with Path('app/src/main/assets/usda-barcodes.bin').open('wb') as out:
        for block in blocks:
            out.write(struct.pack('>I', len(block)))
        for block in blocks:
            out.write(block)

if __name__ == '__main__':
    with zipfile.ZipFile(sys.argv[1]) as archive:
        build(archive)

