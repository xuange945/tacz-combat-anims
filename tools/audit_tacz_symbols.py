# -*- coding: utf-8 -*-
"""
符号审计器：扫描我们的 jar 对某个 TaCZ jar 的所有 com/tacz 引用，
逐条校验「类 / 方法 / 字段」在目标 TaCZ jar 里是否真实存在（含父类继承链）。

用法: python audit_tacz_symbols.py <我们的.jar> <TaCZ.jar>
"""
import io
import sys
import zipfile
from collections import defaultdict


class ClassFile:
    """只解析我们需要的东西：类名、父类、字段表、方法表。"""

    def __init__(self, data):
        self.name = None          # "com/tacz/guns/util/RenderHelper"
        self.super_name = None
        self.methods = set()      # {(name, desc)}
        self.fields = set()       # {(name, desc)}
        self.ref_classes = set()  # 引用的类
        self.ref_methods = set()  # {(owner, name, desc)}
        self.ref_fields = set()   # {(owner, name, desc)}
        self._parse(memoryview(data))

    def _parse(self, b):
        pos = 8  # magic + minor + major
        cp_count = int.from_bytes(b[pos:pos + 2], "big")
        pos += 2
        cp = [None] * cp_count
        i = 1
        while i < cp_count:
            tag = b[pos]
            pos += 1
            if tag == 1:  # Utf8
                ln = int.from_bytes(b[pos:pos + 2], "big")
                pos += 2
                cp[i] = bytes(b[pos:pos + ln]).decode("utf-8", "replace")
                pos += ln
            elif tag in (3, 4):  # Integer / Float
                pos += 4
            elif tag in (5, 6):  # Long / Double
                pos += 8
                i += 1
            elif tag in (7, 8, 16, 19, 20):  # Class / String / MethodType / Module / Package
                cp[i] = ("ref", int.from_bytes(b[pos:pos + 2], "big"))
                pos += 2
            elif tag in (9, 10, 11, 12, 17, 18):  # Fieldref/Methodref/InterfaceMethodref/NameAndType/Dynamic/InvokeDynamic
                a = int.from_bytes(b[pos:pos + 2], "big")
                c = int.from_bytes(b[pos + 2:pos + 4], "big")
                cp[i] = ("pair", tag, a, c)
                pos += 4
            elif tag == 15:  # MethodHandle
                pos += 3
            else:
                raise ValueError("unknown cp tag %d at %d" % (tag, pos))
            i += 1
        self.cp = cp

        def utf8(idx):
            v = cp[idx]
            return v if isinstance(v, str) else None

        def class_name(idx):
            v = cp[idx]
            if isinstance(v, tuple) and v[0] == "ref":
                return utf8(v[1])
            return None

        def name_and_type(idx):
            v = cp[idx]
            if isinstance(v, tuple) and v[0] == "pair" and v[1] == 12:
                return utf8(v[2]), utf8(v[3])
            # NameAndType 也可能被 17/18 复用，这里只处理 12
            return None, None

        # 收集引用
        for entry in cp:
            if not isinstance(entry, tuple) or entry[0] != "pair":
                continue
            tag = entry[1]
            if tag == 7:
                continue
            if tag in (9, 10, 11):
                owner = class_name(entry[2])
                n, d = name_and_type(entry[3])
                if owner and n:
                    if tag == 9:
                        self.ref_fields.add((owner, n, d))
                    else:
                        self.ref_methods.add((owner, n, d))
            elif tag == 7:
                pass
        for entry in cp:
            if isinstance(entry, tuple) and entry[0] == "ref":
                nm = utf8(entry[1])
                # Class 项与 String/Module/Package 共用形状，无法区分；靠后续解析过滤
        # 单独扫 Class 项（tag==7 的位置已丢，重扫一遍太麻烦）——用 ref_classes 从字段/方法 owner 收集足够

        # 类头
        self.access = int.from_bytes(b[pos:pos + 2], "big")
        pos += 2
        this_idx = int.from_bytes(b[pos:pos + 2], "big")
        pos += 2
        super_idx = int.from_bytes(b[pos:pos + 2], "big")
        pos += 2
        self.name = class_name(this_idx)
        self.super_name = class_name(super_idx) if super_idx else None
        if_c = int.from_bytes(b[pos:pos + 2], "big")
        pos += 2 + if_c * 2

        def read_members(pos, into):
            cnt = int.from_bytes(b[pos:pos + 2], "big")
            pos += 2
            for _ in range(cnt):
                pos += 2  # access
                n_idx = int.from_bytes(b[pos:pos + 2], "big")
                pos += 2
                d_idx = int.from_bytes(b[pos:pos + 2], "big")
                pos += 2
                attr_c = int.from_bytes(b[pos:pos + 2], "big")
                pos += 2
                into.add((utf8(n_idx), utf8(d_idx)))
                for _ in range(attr_c):
                    pos += 2
                    ln = int.from_bytes(b[pos:pos + 4], "big")
                    pos += 4 + ln
            return pos

        pos = read_members(pos, self.fields)
        pos = read_members(pos, self.methods)
        self.ref_classes = {o for (o, _, _) in self.ref_methods} | {o for (o, _, _) in self.ref_fields}


def load_tacz(path):
    """建立 TaCZ 的符号索引：类名 -> ClassFile"""
    index = {}
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            if not n.endswith(".class") or n.startswith("META-INF"):
                continue
            try:
                cf = ClassFile(z.read(n))
            except Exception:
                continue
            if cf.name:
                index[cf.name] = cf
    return index


# java/lang/Object 的全部成员：用来分辨「继承自 Object 的合法方法」与「根本不存在的方法」
OBJECT_MEMBERS = {
    ("equals", "(Ljava/lang/Object;)Z"), ("hashCode", "()I"), ("toString", "()Ljava/lang/String;"),
    ("getClass", "()Ljava/lang/Class;"), ("clone", "()Ljava/lang/Object;"),
    ("notify", "()V"), ("notifyAll", "()V"), ("wait", "()V"),
    ("wait", "(J)V"), ("wait", "(JJ)V"), ("finalize", "()V"),
}

PLATFORM_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/mojang/",
                     "net/minecraft/", "net/minecraftforge/", "net/minecraftforge/fml/",
                     "org/joml/", "org/spongepowered/", "net/optifine/", "com/llamalad7/")


def has_member(index, cls, name, desc, kind):
    """
    返回 (状态, 位置)。状态：
      ok            —— 在 TaCZ 自身（含 TaCZ 父类链）找到
      srg           —— MC/Forge 的 SRG 名（m_/f_），归平台契约，不校验
      platform      —— 继承自平台类（MC/Forge/JDK），无法用 TaCZ jar 判
      missing-class —— owner 类在 TaCZ 里不存在（致命）
      missing       —— owner 类存在但成员根本不存在（致命）
    """
    if name.startswith("m_") or name.startswith("f_"):
        return "srg", ""
    seen = set()
    cur = cls
    while cur and cur not in seen:
        seen.add(cur)
        cf = index.get(cur)
        if cf is None:
            if cur == "java/lang/Object":
                # 父类链走到了 Object：只有 Object 真有的方法才算继承来的
                return ("platform", cur) if (name, desc) in OBJECT_MEMBERS else ("missing", cur)
            if cur.startswith(PLATFORM_PREFIXES):
                return "platform", cur
            return "missing", cur
        table = cf.methods if kind == "method" else cf.fields
        if (name, desc) in table:
            return "ok", cur
        cur = cf.super_name
    # 父类链到头：Object 特判
    if cur == "java/lang/Object" or (cur is None and cls == "java/lang/Object"):
        if (name, desc) in OBJECT_MEMBERS:
            return "platform", "java/lang/Object"
        return "missing", "java/lang/Object"
    return "missing", str(cur)



def main():
    ours, tacz = sys.argv[1], sys.argv[2]
    print("审计：%s" % ours)
    print("基线：%s\n" % tacz)
    index = load_tacz(tacz)
    print("TaCZ 符号索引：%d 个类\n" % len(index))

    missing = []
    checked = 0
    skipped = 0
    with zipfile.ZipFile(ours) as z:
        for n in z.namelist():
            if not n.endswith(".class"):
                continue
            try:
                cf = ClassFile(z.read(n))
            except Exception:
                continue
            for owner, nm, desc in sorted(cf.ref_methods):
                if not owner.startswith("com/tacz/"):
                    continue
                checked += 1
                if owner not in index:
                    missing.append((n, "METHOD", owner, nm, desc, "owner-class-missing"))
                    continue
                state, where = has_member(index, owner, nm, desc, "method")
                if state == "missing":
                    missing.append((n, "METHOD", owner, nm, desc, where))
                elif state == "platform":
                    skipped += 1
            for owner, nm, desc in sorted(cf.ref_fields):
                if not owner.startswith("com/tacz/"):
                    continue
                checked += 1
                if owner not in index:
                    missing.append((n, "FIELD", owner, nm, desc, "owner-class-missing"))
                    continue
                state, where = has_member(index, owner, nm, desc, "field")
                if state == "missing":
                    missing.append((n, "FIELD", owner, nm, desc, where))
                elif state == "platform":
                    skipped += 1

    print("检查了 %d 处 com/tacz 引用（其中 %d 处属平台继承，跳过）" % (checked, skipped))
    if not missing:
        print("\n✅ 全部存在，无缺失符号")
        return 0
    print("\n❌ 发现 %d 处缺失符号：" % len(missing))
    for src, kind, owner, nm, desc, where in missing:
        print("  [%s] %s.%s%s   <- %s  (%s)" % (kind, owner, nm, desc, src, where))
    return 1


if __name__ == "__main__":
    sys.exit(main())
