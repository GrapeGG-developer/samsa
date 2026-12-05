#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""hf_upload.py — загрузка APK-зеркала на HuggingFace Dataset (если задан HF_TOKEN).
Запуск: HF_TOKEN=... python3 tools/hf_upload.py <путь-к-apk> <имя-в-репо>
"""
import os, sys

def main():
    if len(sys.argv) < 3:
        print("usage: hf_upload.py <apk> <name>")
        return 1
    token = os.environ.get("HF_TOKEN", "")
    if not token:
        print("HF_TOKEN пуст — зеркало HF пропущено")
        return 0
    try:
        from huggingface_hub import HfApi
    except Exception:
        import subprocess
        subprocess.check_call([sys.executable, "-m", "pip", "install", "-q", "huggingface_hub"])
        from huggingface_hub import HfApi
    api = HfApi(token=token)
    repo = "fdsdfsfds/samsa"
    apk, name = sys.argv[1], sys.argv[2]
    api.upload_file(path_or_fileobj=apk, path_in_repo=name, repo_id=repo, repo_type="dataset")
    api.upload_file(path_or_fileobj=apk + ".sha256", path_in_repo=name + ".sha256", repo_id=repo, repo_type="dataset")
    ver = name.replace("Samsa-v", "").replace("-release.apk", "")
    api.upload_file(path_or_fileobj=__import__("io").BytesIO(
        ("%s|%s\n" % (ver, "https://huggingface.co/datasets/%s/resolve/main/%s" % (repo, name))).encode()),
        path_in_repo="latest.txt", repo_id=repo, repo_type="dataset")
    try:
        api.update_repo_settings(repo_id=repo, repo_type="dataset", private=False)
    except Exception as e:
        print("public:", e)
    print("HF OK:", name)
    return 0

if __name__ == "__main__":
    sys.exit(main())
