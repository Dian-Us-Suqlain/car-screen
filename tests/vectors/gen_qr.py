"""Regenerates tests/vectors/qr.json, the reference matrices the launcher's QR encoder is checked against.

    python3 -m venv /tmp/qrenv && /tmp/qrenv/bin/pip install segno==1.6.6
    /tmp/qrenv/bin/python tests/vectors/gen_qr.py tests/vectors/qr.json

segno 1.6.6 adds a whole zero byte of padding when the data already ends on a byte boundary
(8 - len % 8 is 8, not 0). ISO/IEC 18004 7.4.10 pads only up to the boundary, and so does the
launcher, so that one function is corrected here before the matrices are made. Everything else
(error correction, placement, masks and the mask choice) is segno's own.
"""
import json
import sys

import segno
from segno import encoder


def _padding_to_boundary(buff, version, length):
    buff.extend([0] * ((8 - length % 8) % 8))


encoder.write_padding_bits = _padding_to_boundary

texts = ["HELLO", "http://172.20.10.5:8080", "http://192.168.100.172:8091/" + "x" * 30,
         "http://192.168.43.1:8080/" + "y" * 80]
out = []


def rows(q):
    return ["".join("1" if c else "0" for c in r) for r in q.matrix]


for t in texts:
    q = segno.make(t, error='M', mode='byte', boost_error=False, micro=False)
    out.append({"text": t, "version": q.version, "mask": q.mask, "auto": True, "rows": rows(q)})
for m in range(8):
    q = segno.make(texts[1], error='M', mode='byte', boost_error=False, micro=False, mask=m)
    out.append({"text": texts[1], "version": q.version, "mask": m, "auto": False, "rows": rows(q)})
with open(sys.argv[1], "w") as f:
    json.dump(out, f, indent=0)
print([(o["version"], o["mask"]) for o in out[:4]])
