#!/usr/bin/env python3
"""上游闭源依赖审计工具。

用途：
  1. 从 APK 中导出 dex 类描述符清单，用于对比官方包与自建包的类差异。
  2. 从 AAR 中统计 classes.jar 的类数量、顶层包分布、jni/*.so 清单。
  3. 对比两份类清单，定位官方有而我们缺失的类。

用法：
  python inspect_apk.py dex  <apk> [<apk> ...]           # 输出 <apk>.classes.txt
  python inspect_apk.py aar  <dir-with-aars>            # 输出 aar-report.json
  python inspect_apk.py diff <classes-a.txt> <classes-b.txt> [关键字...]
"""

import collections
import io
import json
import os
import struct
import sys
import zipfile

DEX_HEADER = 0x70


def _uleb128(data, off):
    result = 0
    shift = 0
    while True:
        b = data[off]
        off += 1
        result |= (b & 0x7F) << shift
        if not (b & 0x80):
            return result, off
        shift += 7


def dex_classes(data):
    if data[:3] != b"dex":
        return []
    string_ids_size, string_ids_off = struct.unpack_from("<II", data, 0x38)
    type_ids_size, type_ids_off = struct.unpack_from("<II", data, 0x40)
    class_defs_size, class_defs_off = struct.unpack_from("<II", data, 0x60)

    strings = []
    for i in range(string_ids_size):
        off = struct.unpack_from("<I", data, string_ids_off + i * 4)[0]
        _, p = _uleb128(data, off)
        end = data.index(b"\x00", p)
        strings.append(data[p:end].decode("utf-8", "replace"))

    types = [strings[struct.unpack_from("<I", data, type_ids_off + i * 4)[0]] for i in range(type_ids_size)]
    return [types[struct.unpack_from("<I", data, class_defs_off + i * 32)[0]] for i in range(class_defs_size)]


def cmd_dex(paths):
    for path in paths:
        with zipfile.ZipFile(path) as z:
            names = [n for n in z.namelist() if n.endswith(".dex")]
            sos = sorted((n, z.getinfo(n).file_size) for n in z.namelist() if n.endswith(".so"))
            classes = []
            for name in sorted(names):
                classes += dex_classes(z.read(name))
        out = path + ".classes.txt"
        with open(out, "w", encoding="utf-8") as f:
            f.write("\n".join(classes))
        print(f"{os.path.basename(path)}: dex={len(names)} classes={len(classes)} so={len(sos)} -> {out}")
        for n, s in sos:
            print(f"  {n} {s}")


def aar_entry_report(path):
    rep = {"file": os.path.basename(path), "size": os.path.getsize(path), "jars": {}, "jni": []}
    with zipfile.ZipFile(path) as z:
        for name in z.namelist():
            if name.startswith("jni/") and name.endswith(".so"):
                rep["jni"].append({"entry": name, "size": z.getinfo(name).file_size})
            elif name.endswith(".jar"):
                try:
                    with zipfile.ZipFile(io.BytesIO(z.read(name))) as jz:
                        classes = [n for n in jz.namelist() if n.endswith(".class")]
                        top = collections.Counter("/".join(n.split("/")[:3]) for n in classes)
                        rep["jars"][name] = {"classes": len(classes), "top": top.most_common(12)}
                except Exception as exc:  # 损坏的 classes.jar 也要记录
                    rep["jars"][name] = {"error": str(exc)}
    return rep


def cmd_aar(directory):
    rows = [aar_entry_report(os.path.join(directory, n)) for n in sorted(os.listdir(directory)) if n.endswith(".aar")]
    out = os.path.join(directory, "aar-report.json")
    with open(out, "w", encoding="utf-8") as f:
        json.dump(rows, f, ensure_ascii=False, indent=1)
    print(f"aar={len(rows)} -> {out}")
    for r in rows:
        jars = {k: v.get("classes", v.get("error")) for k, v in r["jars"].items()}
        print(f"{r['file']} {r['size']} jars={jars} jni={len(r['jni'])}")


def _normal(name):
    simple = name.lstrip("L").split("/")[-1]
    return simple[:1].isupper() and len(simple) > 2


def cmd_diff(path_a, path_b, *keywords):
    a = set(open(path_a, encoding="utf-8").read().split("\n"))
    b = set(open(path_b, encoding="utf-8").read().split("\n"))
    only_a = sorted(x for x in a - b if x and all(k in x for k in keywords))
    only_b = sorted(x for x in b - a if x and all(k in x for k in keywords))
    print(f"# 只在 {os.path.basename(path_a)}: {len(only_a)}")
    for x in only_a:
        if _normal(x):
            print(x)
    print(f"# 只在 {os.path.basename(path_b)}: {len(only_b)}")
    for x in only_b:
        if _normal(x):
            print(x)


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 1
    if argv[1] == "dex":
        cmd_dex(argv[2:])
    elif argv[1] == "aar":
        cmd_aar(argv[2])
    elif argv[1] == "diff":
        cmd_diff(*argv[2:])
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
