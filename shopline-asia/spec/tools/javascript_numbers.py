"""Writes src/test/resources/webhook/javascript-numbers.tsv: what a JavaScript engine writes for a fixed list
of IEEE 754 doubles, each named by its 64 bits. ShoplineAsiaCanonicalJsonTest compares the SDK's number text
with it, because SHOPLINE Asia signs the text a JavaScript receiver computes (JSON.stringify).

    python3 -I shopline-asia/spec/tools/javascript_numbers.py [output file]

Needs node on the PATH; standard library only; no network. The list is fixed (no randomness of its own), so a
second run with the same engine writes the same file but for the header's date and version."""
import datetime
import os
import shutil
import struct
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "..", "..", "src", "test", "resources", "webhook",
                                                         "javascript-numbers.tsv")


def bits(x):
    return struct.unpack(">Q", struct.pack(">d", x))[0]


values = []
seen = set()


def add(b):
    b &= (1 << 64) - 1
    if (b >> 52) & 0x7FF == 0x7FF:
        return  # infinity and NaN are no JSON numbers
    if b not in seen:
        seen.add(b)
        values.append(b)


def around(x, both_signs=False):
    """The double, its two neighbours below and its two neighbours above."""
    b = bits(x)
    for delta in (-2, -1, 0, 1, 2):
        if b + delta >= 0:
            add(b + delta)
            if both_signs:
                add((b + delta) | (1 << 63))


# zero and negative zero
add(0)
add(1 << 63)
# both sides of every 5th power of two over the whole range, and of some named ones (2^-24 is the review's case)
for k in list(range(-1074, 1024, 5)) + [-24, -1, 0, 1, 52, 53, 54, 63, 64, 69, 70]:
    if k >= -1022:
        around(2.0 ** k, both_signs=(k % 20 == 0))
    else:
        # a subnormal power of two: its bits are the power itself
        add(1 << (k + 1074))
        add((1 << (k + 1074)) + 1)
        if (1 << (k + 1074)) > 1:
            add((1 << (k + 1074)) - 1)
# subnormals: the smallest, the largest, and the smallest normal numbers
for b in (1, 2, 3, 4, 5, 9, 10, 99, 0x000FFFFFFFFFFFFE, 0x000FFFFFFFFFFFFF, 0x0010000000000000, 0x0010000000000001,
          0x0000000000ABCDEF, 0x00000ABCDEF01234, 0x0008000000000000):
    add(b)
# the largest number
around(1.7976931348623157e308)
# the thresholds of the exponent form: 1e21, and 1e-7 (1e-6 is the smallest number written without an exponent)
for x in (1e21, 1e20, 1e22, 1e23, 9.999999999999999e20, 1e-6, 1e-7, 1.5e-7, 9.999999999999999e-7, 1.234e-6, 1e-5,
          123456789012345680000.0, 1.2345678901234568e22):
    around(x, both_signs=True)
# integers around and above 2^53
for n in (2 ** 53 - 1, 2 ** 53, 2 ** 53 + 2, 2 ** 53 + 4, 9007199254740993, 2 ** 60 + 2 ** 8, 10 ** 15, 10 ** 16, 10 ** 17,
          10 ** 18 + 2 ** 10, 12345678901234567890, 2 ** 63, 2 ** 64, 10 ** 20, 99999999999999990000, 12345678901234567890123):
    around(float(n))
# powers of ten and everyday decimals
for e in range(-30, 31, 3):
    around(float("1e%d" % e))
for x in (0.1, 0.2, 0.3, 0.1 + 0.2, 0.5, 1.5, 4.35, 0.000001234, 100.0, 10.0, 1000.0, 0.01, 5e-324, 1 / 3.0, 2 / 3.0, 3.14159,
          2.718281828459045, 1e100, 1.1, 12.5, 19.99, 1234.5678, 0.07, 0.035, 5.960464477539063e-8, 9.5e-8, 8.41e21, 5e-7,
          4.9e-324, 2.2250738585072014e-308, 2.225073858507201e-308, 1.0000000000000002, 0.9999999999999999):
    add(bits(x))
    add(bits(-x))
# a fixed sample of all bit patterns: a 64-bit linear congruential generator from a fixed start
state = 0x9E3779B97F4A7C15
for _ in range(160):
    state = (state * 6364136223846793005 + 1442695040888963407) & ((1 << 64) - 1)
    add(state)

node = shutil.which("node")
if node is None:
    sys.exit("node is not on the PATH")
SCRIPT = r"""
const lines = require('fs').readFileSync(0, 'utf8').trim().split('\n');
const view = new DataView(new ArrayBuffer(8));
const out = [];
for (const hex of lines) {
  view.setBigUint64(0, BigInt('0x' + hex));
  const x = view.getFloat64(0);
  // JSON.stringify writes a finite number as Number.prototype.toString does, and negative zero as 0
  if (JSON.stringify(x) !== (Object.is(x, -0) ? '0' : String(x))) throw new Error('JSON.stringify differs for ' + hex);
  // and reading the text back gives the same number
  if (!Object.is(JSON.parse(JSON.stringify(x)), Object.is(x, -0) ? 0 : x)) throw new Error('no round trip for ' + hex);
  out.push(hex + '\t' + JSON.stringify(x));
}
process.stdout.write(out.join('\n') + '\n');
"""
version = subprocess.run([node, "--version"], capture_output=True, text=True, check=True).stdout.strip()
v8 = subprocess.run([node, "-p", "process.versions.v8"], capture_output=True, text=True, check=True).stdout.strip()
result = subprocess.run([node, "-e", SCRIPT], input="\n".join("%016x" % b for b in values) + "\n",
                        capture_output=True, text=True, check=True).stdout
os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, "w") as f:
    f.write("# JSON.stringify(x) of a JavaScript engine for the IEEE 754 double with these 64 bits (hexadecimal).\n")
    f.write("# One value per line: the bits, a tab, the text.\n")
    f.write("# Written on %s by node %s (V8 %s) with shopline-asia/spec/tools/javascript_numbers.py; %d values.\n"
            % (datetime.date.today().isoformat(), version, v8, len(values)))
    f.write("# Do not edit by hand: run the script again.\n")
    f.write(result)
print("node %s, V8 %s: %d values written to %s" % (version, v8, len(values), os.path.normpath(OUT)))
