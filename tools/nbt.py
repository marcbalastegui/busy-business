"""
Minimal reader and writer of Minecraft's NBT format (gzipped), with no dependencies. Used by the tools that
build the mod's structure templates (.nbt). Tags are read into plain Python values wrapped in Tag(type, value)
so they can be written back exactly.
"""
import gzip
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class Tag:
    def __init__(self, type, value, list_type=None):
        self.type = type
        self.value = value
        self.list_type = list_type  # element type of a LIST

    def __repr__(self):
        return f"Tag({self.type}, {self.value!r})"


# ---- helpers to build tags
def byte(v): return Tag(BYTE, v)
def short(v): return Tag(SHORT, v)
def int_(v): return Tag(INT, v)
def long_(v): return Tag(LONG, v)
def float_(v): return Tag(FLOAT, v)
def double(v): return Tag(DOUBLE, v)
def string(v): return Tag(STRING, v)
def compound(**kw): return Tag(COMPOUND, dict(kw))
def compound_of(d): return Tag(COMPOUND, dict(d))
def list_(type, items): return Tag(LIST, list(items), type)


def _read(buf, pos, type):
    if type == BYTE: return Tag(BYTE, struct.unpack_from(">b", buf, pos)[0]), pos + 1
    if type == SHORT: return Tag(SHORT, struct.unpack_from(">h", buf, pos)[0]), pos + 2
    if type == INT: return Tag(INT, struct.unpack_from(">i", buf, pos)[0]), pos + 4
    if type == LONG: return Tag(LONG, struct.unpack_from(">q", buf, pos)[0]), pos + 8
    if type == FLOAT: return Tag(FLOAT, struct.unpack_from(">f", buf, pos)[0]), pos + 4
    if type == DOUBLE: return Tag(DOUBLE, struct.unpack_from(">d", buf, pos)[0]), pos + 8
    if type == STRING:
        n = struct.unpack_from(">H", buf, pos)[0]
        return Tag(STRING, buf[pos + 2:pos + 2 + n].decode("utf-8")), pos + 2 + n
    if type in (BYTE_ARRAY, INT_ARRAY, LONG_ARRAY):
        n = struct.unpack_from(">i", buf, pos)[0]
        fmt, size = {BYTE_ARRAY: ("b", 1), INT_ARRAY: ("i", 4), LONG_ARRAY: ("q", 8)}[type]
        vals = list(struct.unpack_from(">" + fmt * n, buf, pos + 4))
        return Tag(type, vals), pos + 4 + n * size
    if type == LIST:
        et = buf[pos]
        n = struct.unpack_from(">i", buf, pos + 1)[0]
        pos += 5
        items = []
        for _ in range(n):
            t, pos = _read(buf, pos, et)
            items.append(t)
        return Tag(LIST, items, et), pos
    if type == COMPOUND:
        d = {}
        while True:
            t = buf[pos]
            pos += 1
            if t == END:
                return Tag(COMPOUND, d), pos
            n = struct.unpack_from(">H", buf, pos)[0]
            name = buf[pos + 2:pos + 2 + n].decode("utf-8")
            pos += 2 + n
            d[name], pos = _read(buf, pos, t)
    raise ValueError(f"unknown tag {type}")


def _write(out, tag):
    t, v = tag.type, tag.value
    if t == BYTE: out += struct.pack(">b", v)
    elif t == SHORT: out += struct.pack(">h", v)
    elif t == INT: out += struct.pack(">i", v)
    elif t == LONG: out += struct.pack(">q", v)
    elif t == FLOAT: out += struct.pack(">f", v)
    elif t == DOUBLE: out += struct.pack(">d", v)
    elif t == STRING:
        b = v.encode("utf-8")
        out += struct.pack(">H", len(b)) + b
    elif t in (BYTE_ARRAY, INT_ARRAY, LONG_ARRAY):
        fmt = {BYTE_ARRAY: "b", INT_ARRAY: "i", LONG_ARRAY: "q"}[t]
        out += struct.pack(">i", len(v)) + struct.pack(">" + fmt * len(v), *v)
    elif t == LIST:
        et = tag.list_type if tag.list_type is not None else (v[0].type if v else END)
        out += struct.pack(">bi", et, len(v))
        for item in v:
            _write(out, item)
    elif t == COMPOUND:
        for name, item in v.items():
            b = name.encode("utf-8")
            out += struct.pack(">bH", item.type, len(b)) + b
            _write(out, item)
        out += b"\x00"


def load(path):
    buf = gzip.decompress(open(path, "rb").read())
    assert buf[0] == COMPOUND
    n = struct.unpack_from(">H", buf, 1)[0]
    tag, _ = _read(buf, 3 + n, COMPOUND)
    return tag


def save(path, tag):
    out = bytearray(b"\x0a\x00\x00")
    _write(out, tag)
    with open(path, "wb") as f:
        f.write(gzip.compress(bytes(out), mtime=0))


def plain(tag):
    """The tag as plain Python values, to print."""
    if tag.type == COMPOUND: return {k: plain(v) for k, v in tag.value.items()}
    if tag.type == LIST: return [plain(v) for v in tag.value]
    return tag.value
