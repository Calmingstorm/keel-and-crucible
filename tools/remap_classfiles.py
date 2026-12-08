"""Classfile and Loom Tiny v2 readers for the Fabric production-name checker.

All class names are JVM internal names (for example, java/lang/Object).
ClassPath uses classpath order and parses class bytes only on first lookup.
"""

from __future__ import annotations

import re
import struct
from contextlib import ExitStack
from dataclasses import dataclass, field
from pathlib import Path
from typing import Iterable, Iterator
from zipfile import ZipFile, ZipInfo


ACC_PUBLIC = 0x0001
ACC_PRIVATE = 0x0002
ACC_PROTECTED = 0x0004
ACC_STATIC = 0x0008
ACC_FINAL = 0x0010
ACC_SUPER = ACC_SYNCHRONIZED = 0x0020
ACC_VOLATILE = ACC_BRIDGE = 0x0040
ACC_TRANSIENT = ACC_VARARGS = 0x0080
ACC_NATIVE = 0x0100
ACC_INTERFACE = 0x0200
ACC_ABSTRACT = 0x0400
ACC_STRICT = 0x0800
ACC_SYNTHETIC = 0x1000
ACC_ANNOTATION = 0x2000
ACC_ENUM = 0x4000
ACC_MODULE = 0x8000

INVOKEVIRTUAL = 0xB6
INVOKESPECIAL = 0xB7
INVOKEINTERFACE = 0xB9


class ClassFormatError(ValueError):
    """A classfile cannot be read by the checker."""


class _Reader:
    def __init__(self, data: bytes | memoryview):
        self.data = memoryview(data)
        self.pos = 0

    def _advance(self, length: int) -> int:
        start = self.pos
        self.pos += length
        if self.pos > len(self.data):
            raise ClassFormatError(f"truncated classfile at byte {start}")
        return start

    def u1(self) -> int:
        return self.data[self._advance(1)]

    def u2(self) -> int:
        return struct.unpack_from(">H", self.data, self._advance(2))[0]

    def u4(self) -> int:
        return struct.unpack_from(">I", self.data, self._advance(4))[0]

    def skip(self, length: int) -> None:
        self._advance(length)

    def take(self, length: int) -> memoryview:
        start = self._advance(length)
        return self.data[start:self.pos]

    def end(self, what: str) -> None:
        if self.pos != len(self.data):
            raise ClassFormatError(f"trailing bytes in {what} at byte {self.pos}")


# Classfile modified UTF-8 encodes NUL using two bytes and supplementary
# characters as two surrogate code units (three bytes each), never four bytes.
_NOT_MODIFIED_UTF8 = re.compile(rb"[\x00\xf0-\xff]")


def _decode_modified_utf8(raw: bytes) -> str:
    if _NOT_MODIFIED_UTF8.search(raw):
        raise ClassFormatError("invalid bytes in CONSTANT_Utf8")
    raw = raw.replace(b"\xc0\x80", b"\x00")
    try:
        return raw.decode("utf-8")
    except UnicodeDecodeError:
        try:
            units = raw.decode("utf-8", errors="surrogatepass")
            return units.encode("utf-16-le", errors="surrogatepass").decode("utf-16-le", errors="surrogatepass")
        except UnicodeDecodeError as exc:
            raise ClassFormatError("invalid bytes in CONSTANT_Utf8") from exc


class _Pool:
    def __init__(self, reader: _Reader):
        count = reader.u2()
        if not count:
            raise ClassFormatError("zero constant pool count")
        self.entries = [None] * count
        index = 1
        while index < count:
            tag = reader.u1()
            if tag == 1:  # Utf8
                self.entries[index] = (tag, bytes(reader.take(reader.u2())))
            elif tag in (7, 8, 16, 19, 20):  # Class, String, MethodType, Module, Package
                self.entries[index] = (tag, reader.u2())
            elif tag in (9, 10, 11, 12, 17, 18):  # Member refs, NameAndType, Dynamic, InvokeDynamic
                self.entries[index] = (tag, reader.u2(), reader.u2())
            elif tag in (3, 4, 15):  # Integer, Float, MethodHandle (not needed by the checker)
                reader.skip(3 if tag == 15 else 4)
            elif tag in (5, 6):  # Long, Double (occupy two slots)
                reader.skip(8)
                index += 1
                if index >= count:
                    raise ClassFormatError("missing second slot of wide constant")
            else:
                raise ClassFormatError(f"unknown constant pool tag {tag} at index {index}")
            index += 1

    def entry(self, index: int, *tags: int) -> tuple:
        entry = self.entries[index] if 0 < index < len(self.entries) else None
        if entry is None or entry[0] not in tags:
            raise ClassFormatError(f"constant pool index {index}: expected tag {' or '.join(map(str, tags))}")
        return entry

    def utf8(self, index: int) -> str:
        tag, value = self.entry(index, 1)
        if isinstance(value, bytes):
            value = _decode_modified_utf8(value)
            self.entries[index] = (tag, value)
        return value

    def class_name(self, index: int) -> str:
        return self.utf8(self.entry(index, 7)[1])

    def method_ref(self, index: int) -> MethodRef:
        tag, owner, nat = self.entry(index, 10, 11)
        _, name, descriptor = self.entry(nat, 12)
        return MethodRef(self.class_name(owner), self.utf8(name), self.utf8(descriptor), tag == 11)


@dataclass(frozen=True)
class MethodRef:
    owner: str
    name: str
    descriptor: str
    is_interface: bool


@dataclass(frozen=True)
class Method:
    name: str
    descriptor: str
    access_flags: int
    code: bytes | None = field(default=None, repr=False)
    exception_handlers: int = 0


@dataclass(frozen=True)
class ClassFile:
    name: str
    access_flags: int
    super_name: str | None
    interfaces: tuple[str, ...]
    methods: tuple[Method, ...]
    origin: str | None
    _pool: _Pool = field(repr=False, compare=False)

    def class_name(self, cp_index: int) -> str:
        return self._pool.class_name(cp_index)

    def method_ref(self, cp_index: int) -> MethodRef:
        return self._pool.method_ref(cp_index)


def _skip_attributes(reader: _Reader) -> None:
    for _ in range(reader.u2()):
        reader.skip(2)  # attribute_name_index
        reader.skip(reader.u4())


def _read_method(reader: _Reader, pool: _Pool) -> Method:
    access = reader.u2()
    name, descriptor = pool.utf8(reader.u2()), pool.utf8(reader.u2())
    code, handlers = None, 0
    for _ in range(reader.u2()):
        attribute = pool.utf8(reader.u2())
        length = reader.u4()
        if attribute != "Code":
            reader.skip(length)
            continue
        if code is not None:
            raise ClassFormatError(f"duplicate Code attribute on {name}{descriptor}")
        body = _Reader(reader.take(length))
        body.skip(4)  # max_stack and max_locals
        code_length = body.u4()
        if not 0 < code_length < 65536:
            raise ClassFormatError(f"invalid Code length on {name}{descriptor}: {code_length}")
        code = bytes(body.take(code_length))
        handlers = body.u2()
        body.skip(8 * handlers)
        _skip_attributes(body)
        body.end("Code attribute")
    return Method(name, descriptor, access, code, handlers)


def parse_class(data: bytes, origin: str | None = None) -> ClassFile:
    """Read hierarchy and method/linkage data, not a full JVMS verification pass."""
    reader = _Reader(data)
    try:
        if reader.u4() != 0xCAFEBABE:
            raise ClassFormatError("not a classfile (bad magic)")
        reader.skip(4)  # minor_version and major_version
        pool = _Pool(reader)
        access, this, superclass = reader.u2(), reader.u2(), reader.u2()
        name = pool.class_name(this)
        super_name = pool.class_name(superclass) if superclass else None
        interfaces = tuple(pool.class_name(reader.u2()) for _ in range(reader.u2()))
        for _ in range(reader.u2()):  # fields
            reader.skip(6)  # access_flags, name_index and descriptor_index
            _skip_attributes(reader)
        methods = tuple(_read_method(reader, pool) for _ in range(reader.u2()))
        _skip_attributes(reader)
        reader.end("classfile")
        return ClassFile(name, access, super_name, interfaces, methods, origin, pool)
    except ClassFormatError as exc:
        if origin is None:
            raise
        raise ClassFormatError(f"{origin}: {exc}") from exc


_VERSION_ENTRY = re.compile(r"META-INF/versions/([1-9][0-9]*)/(.+)")


def _multi_release(archive: ZipFile) -> bool:
    try:
        manifest = archive.read("META-INF/MANIFEST.MF")
    except KeyError:
        return False
    # Read the main section only and unfold continuation lines.
    lines: list[bytes] = []
    for line in manifest.splitlines():
        if not line:
            break
        if line.startswith(b" ") and lines:
            lines[-1] += line[1:]
        else:
            lines.append(line)
    return any(line.lower() == b"multi-release: true" for line in lines)


def _class_entry(entry: str) -> str | None:
    if not entry.endswith(".class") or entry.startswith("META-INF/"):
        return None
    name = entry[:-len(".class")]
    if name == "module-info" or any(not part or "." in part for part in name.split("/")):
        return None
    return name


class ClassPath:
    """Index a set of JARs, JMODs or directories in order, first entry wins.

    Use as a context manager. Methods and constants are cached for each looked-up
    class until exit. Java 21 is the default multi-release JAR target.
    """

    def __init__(self, paths: Iterable[str | Path], java_release: int = 21):
        self.paths = tuple(Path(path) for path in paths)
        self.java_release = java_release
        self._files: dict[str, tuple[Path, ZipFile | None, ZipInfo | None]] = {}
        self._cache: dict[str, ClassFile] = {}
        self._stack: ExitStack | None = None

    def _index(self, path: Path, stack: ExitStack) -> None:
        if path.is_dir():
            for file in sorted(path.rglob("*.class")):
                name = _class_entry(file.relative_to(path).as_posix())
                if name is not None and file.is_file():
                    self._files.setdefault(name, (file, None, None))
            return
        archive = stack.enter_context(ZipFile(path))
        jmod = path.suffix.lower() == ".jmod"
        multi_release = not jmod and self.java_release >= 9 and _multi_release(archive)
        entries: dict[str, tuple[int, ZipInfo]] = {}
        for info in archive.infolist():
            entry, version = info.filename, 0
            if jmod:
                if not entry.startswith("classes/"):
                    continue
                entry = entry[len("classes/"):]
            elif multi_release and (match := _VERSION_ENTRY.fullmatch(entry)):
                version, entry = int(match[1]), match[2]
                if not 9 <= version <= self.java_release:
                    continue
            name = _class_entry(entry)
            if name is not None and (name not in entries or version > entries[name][0]):
                entries[name] = (version, info)
        for name, (_, info) in entries.items():
            self._files.setdefault(name, (path, archive, info))

    def __enter__(self) -> ClassPath:
        if self._stack is not None:
            raise RuntimeError("ClassPath is already open")
        with ExitStack() as stack:
            try:
                for path in self.paths:
                    self._index(path, stack)
            except BaseException:
                self._files.clear()
                raise
            self._stack = stack.pop_all()
        return self

    def __exit__(self, *exc) -> None:
        self._stack.close()
        self._stack = None
        self._files.clear()
        self._cache.clear()

    def names(self) -> Iterator[str]:
        if self._stack is None:
            raise RuntimeError("ClassPath is not open")
        return iter(self._files)

    def get(self, name: str) -> ClassFile | None:
        if self._stack is None:
            raise RuntimeError("ClassPath is not open")
        if name in self._cache:
            return self._cache[name]
        entry = self._files.get(name)
        if entry is None:
            return None
        path, archive, info = entry
        origin = f"{path}!/{info.filename}" if info is not None else str(path)
        cls = parse_class(archive.read(info) if archive is not None else path.read_bytes(), origin)
        if cls.name != name:
            raise ClassFormatError(f"{origin}: declares {cls.name}, expected {name}")
        self._cache[name] = cls
        return cls


_FIELD_TYPE = re.compile(r"\[*(?:[BCDFIJSZ]|L[^.;\[]+;)")


def _method_types(descriptor: str) -> tuple[tuple[str, ...], str]:
    if not descriptor.startswith("("):
        raise ValueError(f"invalid method descriptor {descriptor!r}")
    arguments = []
    pos = 1
    while match := _FIELD_TYPE.match(descriptor, pos):
        arguments.append(match[0])
        pos = match.end()
    if descriptor[pos:pos + 1] != ")":
        raise ValueError(f"invalid method descriptor {descriptor!r}")
    returns = descriptor[pos + 1:]
    if returns != "V" and not _FIELD_TYPE.fullmatch(returns):
        raise ValueError(f"invalid method descriptor {descriptor!r}")
    return tuple(arguments), returns


def _remap_descriptor(descriptor: str, names: dict[str, str]) -> str:
    if descriptor.startswith("("):
        _method_types(descriptor)
    elif not _FIELD_TYPE.fullmatch(descriptor):
        raise ValueError(f"invalid descriptor {descriptor!r}")
    return re.sub(r"L([^;]+);", lambda m: f"L{names.get(m[1], m[1])};", descriptor)


@dataclass(frozen=True)
class Forwarder:
    opcode: int
    reference: MethodRef
    receiver_cast: str | None


_LOADS = {  # type category -> generic load, compact load_0, slot width, return
    "I": (0x15, 0x1A, 1, 0xAC),
    "J": (0x16, 0x1E, 2, 0xAD),
    "F": (0x17, 0x22, 1, 0xAE),
    "D": (0x18, 0x26, 2, 0xAF),
    "A": (0x19, 0x2A, 1, 0xB0),
}


def _load_type(descriptor: str) -> str:
    return "A" if descriptor[0] in "L[" else "I" if descriptor[0] in "BCISZ" else descriptor[0]


def _consume_load(code: bytes, pos: int, category: str, slot: int) -> int | None:
    generic, compact, _, _ = _LOADS[category]
    if slot < 4 and code[pos:pos + 1] == bytes([compact + slot]):
        return pos + 1
    if slot < 256 and code[pos:pos + 2] == bytes([generic, slot]):
        return pos + 2
    if code[pos:pos + 4] == bytes([0xC4, generic, slot >> 8, slot & 0xFF]):
        return pos + 4
    return None


def straight_line_forwarder(owner: ClassFile, method: Method) -> Forwarder | None:
    """Recognize only a direct, unmodified instance call and typed return.

    Requires `this`, optionally cast once, then the original arguments in order,
    one non-static invoke with an identical descriptor, and the right return.
    The caller must still resolve the invocation and validate its target and
    receiver/cast against the hierarchy. This is not a bytecode verifier.
    """
    code = method.code
    if (not code or method.exception_handlers or method.name.startswith("<")
            or method.access_flags & (ACC_STATIC | ACC_ABSTRACT | ACC_NATIVE)):
        return None
    try:
        arguments, returns = _method_types(method.descriptor)
        pos = _consume_load(code, 0, "A", 0)
        if pos is None:
            return None
        cast = None
        if code[pos:pos + 1] == b"\xc0":  # checkcast
            if len(code) - pos < 3:
                return None
            cast = owner.class_name(int.from_bytes(code[pos + 1:pos + 3], "big"))
            pos += 3
        slot = 1
        for argument in arguments:
            category = _load_type(argument)
            pos = _consume_load(code, pos, category, slot)
            if pos is None:
                return None
            slot += _LOADS[category][2]
            if slot > 255:
                return None
        if len(code) - pos < 4 or code[pos] not in (INVOKEVIRTUAL, INVOKESPECIAL, INVOKEINTERFACE):
            return None
        opcode = code[pos]
        reference = owner.method_ref(int.from_bytes(code[pos + 1:pos + 3], "big"))
        if reference.descriptor != method.descriptor or reference.name.startswith("<"):
            return None
        pos += 3
        if opcode == INVOKEINTERFACE:
            if not reference.is_interface or code[pos:pos + 2] != bytes([slot, 0]):
                return None
            pos += 2
        elif opcode == INVOKEVIRTUAL and reference.is_interface:
            return None
        expected = 0xB1 if returns == "V" else _LOADS[_load_type(returns)][3]
        if code[pos:] == bytes([expected]):
            return Forwarder(opcode, reference, cast)
    except ValueError:
        return None
    return None


_TINY_ESCAPES = {"\\": "\\", "n": "\n", "r": "\r", "0": "\0", "t": "\t"}


def _unescape_tiny(name: str) -> str:
    def replace(match: re.Match) -> str:
        escaped = match[0][1:]
        if escaped not in _TINY_ESCAPES:
            raise ValueError(f"invalid Tiny escape {match[0]!r}")
        return _TINY_ESCAPES[escaped]

    return re.sub(r"\\(?:.|$)", replace, name)


class TinyMappings:
    """Direct Tiny v2 mappings from named to intermediary (no inheritance)."""

    def __init__(self, classes: dict[str, str], methods: dict[tuple[str, str, str], str]):
        self._classes, self._methods = classes, methods

    @classmethod
    def read(cls, path: str | Path) -> TinyMappings:
        try:
            return cls.parse(Path(path).read_text(encoding="utf-8"))
        except ValueError as exc:
            raise ValueError(f"{path}: {exc}") from exc

    @classmethod
    def parse(cls, text: str) -> TinyMappings:
        lines = iter(text.splitlines())
        header = next(lines, "").split("\t")
        if header[:3] != ["tiny", "2", "0"]:
            raise ValueError("expected a Tiny v2.0 header")
        namespaces = header[3:]
        if ("named" not in namespaces or "intermediary" not in namespaces
                or "" in namespaces or len(namespaces) != len(set(namespaces))):
            raise ValueError("Tiny header must have distinct namespaces including named and intermediary")
        named, intermediary = namespaces.index("named"), namespaces.index("intermediary")
        classes, first_to_named = {}, {}
        pending_methods = []
        owner, has_class, escaped = None, False, False

        def names(columns: list[str]) -> list[str]:
            # Loom can omit empty trailing names (e.g. on <clinit>).
            if not columns or not columns[0] or len(columns) > len(namespaces):
                raise ValueError("invalid name columns")
            columns += [""] * (len(namespaces) - len(columns))
            return [_unescape_tiny(value) for value in columns] if escaped else columns

        def put(table: dict, key, value: str) -> None:
            if table.setdefault(key, value) != value:
                raise ValueError(f"conflicting mapping for {key!r}")

        for number, line in enumerate(lines, 2):
            columns = line.split("\t")
            if not line:
                continue
            try:
                if columns[0] == "c":
                    has_class = True
                    values = names(columns[1:])
                    owner = values[named] or None
                    if owner is not None:
                        put(first_to_named, values[0], owner)
                        if values[intermediary]:
                            put(classes, owner, values[intermediary])
                elif not has_class and columns[:2] == ["", "escaped-names"]:
                    escaped = True
                elif has_class and columns[:2] == ["", "m"]:
                    values = names(columns[3:])
                    if owner is not None and values[named] and values[intermediary]:
                        pending_methods.append((number, owner, values[named], columns[2], values[intermediary]))
            except ValueError as exc:
                raise ValueError(f"Tiny line {number}: {exc}") from exc

        methods = {}
        for number, owner, name, descriptor, target in pending_methods:
            try:
                # Tiny descriptors are always in the first namespace, not
                # necessarily intermediary. All classes are known by this pass.
                descriptor = _remap_descriptor(descriptor, first_to_named)
                if not descriptor.startswith("("):
                    raise ValueError(f"invalid method descriptor {descriptor!r}")
                put(methods, (owner, name, descriptor), target)
            except ValueError as exc:
                raise ValueError(f"Tiny line {number}: {exc}") from exc
        return cls(classes, methods)

    def map_class(self, name: str) -> str:
        return self._classes.get(name, name)

    def map_descriptor(self, descriptor: str) -> str:
        return _remap_descriptor(descriptor, self._classes)

    def map_method(self, owner: str, name: str, descriptor: str) -> str | None:
        return self._methods.get((owner, name, descriptor))
