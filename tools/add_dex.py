"""Insert classes.dex into the APK produced by aapt2 link."""
import shutil
import sys
import zipfile

src_apk, dex_path, dst_apk = sys.argv[1], sys.argv[2], sys.argv[3]

with zipfile.ZipFile(src_apk, "r") as zin:
    names = set(zin.namelist())
    if "classes.dex" in names:
        raise SystemExit("base apk already contains classes.dex")
    with zipfile.ZipFile(dst_apk, "w") as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            zi = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zout.writestr(zi, data)
        dex_info = zipfile.ZipInfo("classes.dex", date_time=(2026, 1, 1, 0, 0, 0))
        dex_info.compress_type = zipfile.ZIP_DEFLATED
        with open(dex_path, "rb") as f:
            zout.writestr(dex_info, f.read())

print("packaged", dst_apk)
