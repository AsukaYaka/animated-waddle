"""可选的 TMDB 和交流群配置，仅供设置了 ani.config.key 的构建使用。

脚本将密文写入本地配置和本仓库 lists 分支。带钥匙的客户端定期读取该分支。
TV 工作流默认不注入钥匙。弹弹play 凭据仅通过独立的构建配置提供。
随 APK 分发的钥匙可以提取，请勿在此处保存服务端私钥或用户令牌。

用法 (仓库根目录, 前缀 `uv run --no-project --with cryptography python scripts/app-config.py`):
    keygen                         # 新钥匙写进 local.properties (已有就不动: 换钥匙会让已装的应用解不开新配置)
    import-legacy                  # 把 local.properties 里已有的明文属性 (ani.<名字>) 收进配置, 配置里已有的不动
    set chat.qq.id=123 chat.qq.link=https://...   # 改几项
    unset chat.telegram.link       # 去掉几项 (应用就用包里内置的)
    show [--ref lists|origin/lists] [--reveal]    # 看配置里有哪些项 (默认打码; 不给 --ref 看 local.properties 里的)
改配置的命令都会: 写 local.properties 的 `ani.config.sealed` + 在本地 lists 分支提交一次 (不碰工作区); 之后 `git push origin lists` 才生效.

明文逐行 `名字=值`; 密文格式与加解密在 scripts/sealed_text.py (与应用、build-logic 同一个格式).
"""
import argparse
import os
import sys

from lists_branch import commit_files, git
from sealed_text import PURPOSE_APP_CONFIG, ROOT, b64e, open_token as open_sealed, read_props, seal as seal_text, write_prop

FILE = "app-config.txt"
# 应用会读的项 (RemoteAppConfig); 缺了的在 show / 改完时提醒
KNOWN = ["chat.qq.id", "chat.qq.link", "chat.telegram.link", "tmdb.api.token"]


def seal(config: dict, key: str) -> str:
    return seal_text("".join(f"{k}={v}\n" for k, v in sorted(config.items())), key, PURPOSE_APP_CONFIG)


def open_token(token: str, key: str):
    plain = open_sealed(token, key, PURPOSE_APP_CONFIG)
    return None if plain is None else dict(line.split("=", 1) for line in plain.splitlines() if "=" in line)


def commit_to_branch(token: str, message: str) -> str:
    """把 app-config.txt 写进本地 lists 分支 (scripts/lists_branch.py), 不碰工作区."""
    return commit_files({FILE: (token + "\n").encode()}, message)


def mask(value: str) -> str:
    return value if len(value) <= 4 else value[:3] + "…" + f"({len(value)} 字)"


def print_config(config: dict, reveal: bool) -> None:
    for k in sorted(config):
        print(f"  {k} = {config[k] if reveal else mask(config[k])}")
    missing = [k for k in KNOWN if not config.get(k)]
    if missing:
        print("  没有的项 (应用用包里内置的):", ", ".join(missing))


def current_config(props: dict, key: str) -> dict:
    sealed = props.get("ani.config.sealed")
    if not sealed:
        return {}
    config = open_token(sealed, key)
    if config is None:
        raise SystemExit("local.properties 里的 ani.config.sealed 用现在的钥匙解不开 (钥匙换过?)")
    return config


def main() -> None:
    sys.stdout.reconfigure(encoding="utf-8")
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("keygen")
    for name in ("import-legacy", "set", "unset"):
        p = sub.add_parser(name)
        if name == "set":
            p.add_argument("items", nargs="+", metavar="名字=值")
        if name == "unset":
            p.add_argument("names", nargs="+", metavar="名字")
        p.add_argument("--message", default="app-config: 更新应用配置")
    p = sub.add_parser("show")
    p.add_argument("--ref", help="看哪个分支上的 app-config.txt (如 lists、origin/lists); 不给就看 local.properties 的 ani.config.sealed")
    p.add_argument("--reveal", action="store_true", help="显示明文 (默认打码)")
    a = ap.parse_args()

    props = read_props()
    key = props.get("ani.config.key", "")
    if a.cmd == "keygen":
        if key:
            raise SystemExit("local.properties 里已经有 ani.config.key; 换钥匙会让已装的应用解不开新配置, 要换先手动删掉那行")
        write_prop("ani.config.key", b64e(os.urandom(32)))
        print("新钥匙已写进 local.properties (ani.config.key)")
        return
    if not key:
        raise SystemExit("local.properties 里没有 ani.config.key, 先 keygen (或从备份抄回来)")
    if a.cmd == "show":
        token = git("show", f"{a.ref}:{FILE}") if a.ref else props.get("ani.config.sealed", "")
        if not token:
            raise SystemExit("没有密文 (local.properties 里没有 ani.config.sealed; 或指定 --ref)")
        config = open_token(token, key)
        if config is None:
            raise SystemExit("用现在的钥匙解不开")
        print_config(config, a.reveal)
        return

    config = current_config(props, key)
    if a.cmd == "import-legacy":
        for name in KNOWN:
            if not config.get(name) and props.get(f"ani.{name}"):
                config[name] = props[f"ani.{name}"]
    elif a.cmd == "set":
        for item in a.items:
            if "=" not in item:
                raise SystemExit(f"要写成 名字=值: {item}")
            name, value = item.split("=", 1)
            if name.strip() not in KNOWN:
                raise SystemExit("不支持的配置项。可用项为 " + ", ".join(KNOWN))
            config[name.strip()] = value.strip()
    elif a.cmd == "unset":
        for name in a.names:
            config.pop(name, None)
    token = seal(config, key)
    assert open_token(token, key) == config
    write_prop("ani.config.sealed", token)
    commit = commit_to_branch(token, a.message)
    print("已写 local.properties 的 ani.config.sealed, 本地 lists 分支:", commit[:10])
    print_config(config, reveal=False)
    print("推上去才生效: git push origin lists")


if __name__ == "__main__":
    main()
