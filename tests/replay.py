"""Replay anonymous Android advertisements without needing tshark or the original phones."""
from pathlib import Path
from collections import Counter
import sys
count=Counter()
last=0
for row in (Path(__file__).parent/'samsung-advertisements.tsv').read_text().splitlines():
    delta,rssi,addr,data=row.split()
    assert int(delta)>=last and -127<=int(rssi)<=20
    last=int(delta)
    assert addr in ('C2:00:00:00:00:7A','C2:00:00:00:00:7B')
    payload=bytes.fromhex(data)
    count[addr]+=1
    found=False
    manufacturer=None
    while payload and payload[0]:
        n=payload[0]
        assert n<len(payload)
        field=payload[1:n+1]
        if field[0] in (2,3) and b'\xe0\xff' in field[1:]:found=True
        if field[:3]==b'\xff\x05\x01':manufacturer=field[3:]
        payload=payload[1+n:]
    assert found and manufacturer and len(manufacturer)==11
    print(addr,manufacturer.hex())
assert sorted(count.values())==[77,114]
