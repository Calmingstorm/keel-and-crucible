import importlib.util
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

from test_remap_classfiles import ClassBytes, u2

TOOLS = Path(__file__).resolve().parents[2] / 'tools'
sys.path.insert(0, str(TOOLS))
try:
    from remap_classfiles import ACC_ABSTRACT, ACC_INTERFACE, ACC_PUBLIC, ACC_STATIC
    from remap_classfiles import ClassFile, Forwarder, Method, MethodRef, TinyMappings, parse_class

    spec = importlib.util.spec_from_file_location('check_remap', TOOLS / 'check-remap.py')
    check_remap = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(check_remap)
finally:
    sys.path.pop(0)


class PathStub(dict):
    def names(self):
        return iter(self)


def cls(name, super_name='java/lang/Object', interfaces=(), methods=(), flags=ACC_PUBLIC):
    return ClassFile(name, flags, super_name, interfaces, methods, name, None)


def method(name, desc='()V', flags=ACC_PUBLIC, code=None):
    return Method(name, desc, flags, code)


class AuditTests(unittest.TestCase):
    def audit(self, named, production, named_external, production_external, mapping=''):
        subjects = PathStub((c.name, c) for c in named)
        output = PathStub((c.name, c) for c in production)
        root = cls('java/lang/Object', None)
        n = PathStub((c.name, c) for c in [root, *named_external, *named])
        p = PathStub((c.name, c) for c in [root, *production_external, *production])
        return check_remap.Audit(subjects, output, n, p, TinyMappings.parse('tiny\t2\t0\tnamed\tintermediary\n' + mapping))

    def test_split_declared_family_with_remapped_descriptors(self):
        mapping = 'c\tgame/Item\tgame/A\n\tm\t(Lgame/Arg;)V\tuseOn\tm_1\nc\tgame/Arg\tgame/B\n'
        old = method('useOn', '(Lgame/Arg;)V')
        same = method('useOn', '(Lgame/B;)V')
        new = method('m_1', '(Lgame/B;)V')
        i = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE
        audit = self.audit([
            cls('mod/Interaction', methods=(old,), flags=i),
            cls('mod/Item', 'game/Item', ('mod/Interaction',), (old,)),
            cls('mod/Other', interfaces=('mod/Interaction',), methods=(old,)),
        ], [
            cls('mod/Interaction', methods=(same,), flags=i),
            cls('mod/Item', 'game/A', ('mod/Interaction',), (new,)),
            cls('mod/Other', interfaces=('mod/Interaction',), methods=(same,)),
        ], [cls('game/Item', methods=(old,))], [cls('game/A', methods=(new,))], mapping)
        self.assertEqual(audit.run(), 3)
        self.assertEqual(audit.count['declared overrides'], 3)
        self.assertEqual(len(audit.errors), 1)
        self.assertIn('mod/Item#m_1(Lgame/B;)V does not override mod/Interaction#useOn', audit.errors[0])

    def inherited(self, default=False, child_method=None):
        mapping = 'c\tgame/Entity\tgame/A\n\tm\t()I\tgetPos\tm_2\n'
        i = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE
        decl = method('getPos', '()I', ACC_PUBLIC if default else ACC_PUBLIC | ACC_ABSTRACT)
        return self.audit([
            cls('mod/Pos', methods=(decl,), flags=i),
            cls('mod/Child', 'game/Entity', ('mod/Pos',), (child_method,) if child_method else ()),
        ], [
            cls('mod/Pos', methods=(decl,), flags=i),
            cls('mod/Child', 'game/A', ('mod/Pos',), (child_method,) if child_method else ()),
        ], [cls('game/Entity', methods=(method('getPos', '()I'),))],
            [cls('game/A', methods=(method('m_2', '()I'),))], mapping)

    def test_inherited_mismatch_and_nonforwarding_default(self):
        for default in (False, True):
            with self.subTest(default=default):
                audit = self.inherited(default)
                audit.run()
                self.assertEqual(audit.count['inherited interface implementations'], 1)
                self.assertEqual(len(audit.errors), 1)
                self.assertIn('no verified forwarding default', audit.errors[0])

    def test_verified_default_must_call_original_virtual_target_on_receiver(self):
        real = Forwarder(0xB6, MethodRef('game/A', 'm_2', '()I', False), 'game/A')
        wrong = Forwarder(0xB6, MethodRef('game/A', 'getPos', '()I', False), 'game/A')
        bad_cast = Forwarder(0xB6, MethodRef('game/A', 'm_2', '()I', False), 'mod/Sibling')
        bad_owner = Forwarder(0xB6, MethodRef('mod/Sibling', 'm_2', '()I', False), 'game/A')
        cases = ((real, True), (wrong, False), (bad_cast, False), (bad_owner, False))
        for forwarder, accepted in cases:
            with self.subTest(forwarder=forwarder):
                audit = self.inherited(True)
                audit.production.path['mod/Sibling'] = cls('mod/Sibling', 'game/A')
                with patch.object(check_remap, 'straight_line_forwarder', return_value=forwarder):
                    audit.run()
                self.assertEqual(not audit.errors, accepted)

    def test_static_method_does_not_implement_interface(self):
        static = method('getPos', '()I', ACC_PUBLIC | ACC_STATIC)
        audit = self.inherited(child_method=static)
        audit.run()
        self.assertEqual(audit.count['declared overrides'], 0)
        self.assertEqual(audit.count['inherited interface implementations'], 1)

    def test_valid_cast_but_symbolic_owner_cannot_resolve_into_subclass(self):
        # Both candidate owners are valid casts for Child. The production
        # implementation is declared by game/A, which extends game/Base.
        # Only game/A.m_2 resolves. game/Base.m_2 would fail at linkage.
        flags = ACC_PUBLIC | ACC_ABSTRACT | ACC_INTERFACE
        for symbolic_owner, accepted in [('game/Base', False), ('game/A', True)]:
            with self.subTest(symbolic_owner=symbolic_owner):
                audit = self.inherited(True)
                audit.named.path['game/Entity'] = cls('game/Entity', 'game/Base', methods=(method('getPos', '()I'),))
                audit.production.path['game/A'] = cls('game/A', 'game/Base', methods=(method('m_2', '()I'),))
                for hierarchy in (audit.named, audit.production):
                    hierarchy.path['game/Base'] = cls('game/Base')

                fixture = ClassBytes()
                # Actual classfile bytecode, not a mocked forwarder. The cast
                # always succeeds; only the Methodref changes between cases.
                cast = fixture.klass('game/A')
                ref = fixture.method_ref(symbolic_owner, 'm_2', '()I')
                body = b'\x2a\xc0' + u2(cast) + b'\xb6' + u2(ref) + b'\xac'
                proxy = fixture.method('getPos', '()I', code=body)
                declaration = parse_class(fixture.finish(name='mod/Pos', flags=flags, methods=[proxy]))
                audit.output['mod/Pos'] = audit.production.path['mod/Pos'] = declaration

                audit.run()
                self.assertEqual(audit.count['proven forwarding defaults'], int(accepted))
                self.assertEqual(len(audit.errors), int(not accepted))
                if not accepted:
                    self.assertIn('no verified forwarding default', audit.errors[0])

    def test_missing_supertype_is_not_silently_ignored(self):
        c = cls('mod/C', 'missing/Base')
        audit = self.audit([c], [c], [], [])
        with self.assertRaisesRegex(ValueError, 'named classpath is missing missing/Base'):
            audit.run()
