"""Measure the uncompressed layer bytes of an image saved with docker image save."""

import gzip
import json
import shutil
import sys
import tarfile


class ByteCounter:
    def __init__(self):
        self.size = 0

    def write(self, data):
        self.size += len(data)


with tarfile.open(sys.argv[1]) as archive:
    manifest, = json.load(archive.extractfile("manifest.json"))
    total = 0
    for layer in manifest["Layers"]:
        with archive.extractfile(layer) as blob:
            if blob.peek(2)[:2] == b"\x1f\x8b":
                counter = ByteCounter()
                with gzip.GzipFile(fileobj=blob) as source:
                    shutil.copyfileobj(source, counter)
                total += counter.size
            else:
                total += archive.getmember(layer).size
print(f"Uncompressed OCI layers: {total} bytes")
assert total < 150_000_000
