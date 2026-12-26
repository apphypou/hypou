"""Inspect a built Debug app's configuration before authorized staging use.

This is a local consistency gate only: no network, key disclosure, signing,
simulator installation, or proof that the named project is actually isolated.
"""
from argparse import ArgumentParser
from pathlib import Path
import plistlib
import re
import subprocess
import sys
from xml.parsers.expat import ExpatError


def require(ok, message):
    if not ok:
        raise ValueError(message)


def valid_staging_host(host, links=False):
    # Match AppleHosts.open/HostPolicy.StagingConfig (canonical host only),
    # and the shorter namespace limit for preview PKCE in LiveHostState.
    return (
        isinstance(host, str)
        and 1 <= len(host) <= (61 if links else 63)
        and re.fullmatch(r"[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?", host) is not None
        and all(
            label and len(label) <= 63
            and not label.startswith("-") and not label.endswith("-")
            for label in host.split(".")
        )
    )


def check_bundle(plist, approved_host, platform, mode):
    require(isinstance(plist, dict), "Info.plist inválido.")
    require(mode in ("otp", "preview-links"), "Modo de homologação inválido.")
    links = mode == "preview-links"
    require(valid_staging_host(approved_host, links), "Hostname de homologação aprovado inválido.")
    require(platform in ("iPhoneSimulator", "iPhoneOS"), "Plataforma de homologação inválida.")
    require(
        plist.get("CFBundleExecutable") == "HypouKMP"
        and plist.get("CFBundleIdentifier") == "app.hypou.kmp.dev"
        and plist.get("CFBundlePackageType") == "APPL",
        "O artefato deve ser o app Debug de homologação (não Release).",
    )
    require(
        plist.get("CFBundleSupportedPlatforms") == [platform],
        "A plataforma do artefato não corresponde à solicitada.",
    )
    require(plist.get("HypouStagingEnabled") == "YES", "Homologação não habilitada neste app.")
    require(
        plist.get("HypouStagingHost") == approved_host,
        "O hostname incorporado difere do ambiente aprovado.",
    )
    key = plist.get("HypouStagingPublicKey")
    require(
        isinstance(key, str)
        and re.fullmatch(r"sb_publishable_[A-Za-z0-9_-]{8,256}", key) is not None,
        "Somente uma chave publicável de homologação é aceita.",
    )
    if links:
        require(plist.get("HypouPreviewEmailLinks") is True, "Callbacks de prévia não habilitados.")
        require(
            plist.get("CFBundleURLTypes") == [{
                "CFBundleURLName": "app.hypou.nativepreview.auth",
                "CFBundleURLSchemes": ["app.hypou.nativepreview"],
            }],
            "Somente o esquema exclusivo de prévia pode estar registrado.",
        )
    else:
        require(
            "HypouPreviewEmailLinks" not in plist and "CFBundleURLTypes" not in plist,
            "O modo OTP não deve registrar callbacks nem habilitar links.",
        )
    # Deliberately do not return a copy of the plist, URLs or publishable key.
    return True


def check_device_entitlements(ent, bundle, caps, team, app_id, hosts):
    """Offline consistency, not provisioning-profile validity or server/device evidence."""
    require(isinstance(ent, dict), "Direitos de assinatura inválidos.")
    caps = set(caps)
    require(bool(caps) and caps <= {"push", "apple-login", "universal-links"},
            "Capacidades de homologação inválidas.")
    require(isinstance(team, str) and re.fullmatch("[A-Z0-9]{10}", team)
            and ent.get("com.apple.developer.team-identifier") == team,
            "A equipe assinante não corresponde à aprovada.")
    # The App ID prefix can differ from the Team ID for older teams.
    require(bundle == "app.hypou.kmp.dev" and isinstance(app_id, str)
            and re.fullmatch(r"[A-Z0-9]{10}\.app\.hypou\.kmp\.dev", app_id)
            and ent.get("application-identifier") == app_id,
            "O identificador assinado não corresponde ao Debug aprovado.")
    require(ent.get("get-task-allow") is True, "A assinatura não é de desenvolvimento.")
    groups = ent.get("keychain-access-groups", [])
    require(isinstance(groups, list) and all(g == app_id for g in groups),
            "O grupo Keychain não é exclusivo da homologação.")
    for cap, key, expected in (
        ("push", "aps-environment", "development"),
        ("apple-login", "com.apple.developer.applesignin", ["Default"]),
    ):
        require((ent.get(key) == expected) if cap in caps else (key not in ent),
                "A assinatura difere das capacidades solicitadas.")
    prod_hosts = {"app.hypou.app", "hypou.app", "www.hypou.app"}
    require(isinstance(hosts, list) and
            all(valid_staging_host(h) and "." in h and h not in prod_hosts for h in hosts)
            and len(set(hosts)) == len(hosts)
            and bool(hosts) == ("universal-links" in caps),
            "Forneça apenas os domínios isolados e aprovados de links universais.")
    key = "com.apple.developer.associated-domains"
    if "universal-links" in caps:
        actual = ent.get(key)
        require(isinstance(actual, list) and all(isinstance(s, str) for s in actual)
                and len(actual) == len(hosts) and set(actual) == {"applinks:" + h for h in hosts},
                "A lista de domínios associados não corresponde à homologação.")
    else:
        require(key not in ent, "O artefato possui domínios associados não solicitados.")


def signed_entitlements(app):
    require(sys.platform == "darwin", "A assinatura do artefato deve ser inspecionada no macOS.")
    # Read from this exact signed bundle. A caller-supplied plist is not equivalent.
    path = str(app.resolve())
    try:
        for args in (["--verify", "--strict"], ["--display", "--entitlements", "-"]):
            run = subprocess.run(["/usr/bin/codesign", *args, path], stdin=subprocess.DEVNULL,
                                 stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, timeout=30)
            require(run.returncode == 0, "Não foi possível validar a assinatura de desenvolvimento.")
        try:
            return plistlib.loads(run.stdout)
        except ValueError:
            raise ValueError("A assinatura não contém um plist válido.") from None
    except (OSError, subprocess.TimeoutExpired, TypeError, plistlib.InvalidFileException,
            ExpatError, OverflowError, RecursionError):
        raise ValueError("Não foi possível ler os direitos da assinatura de desenvolvimento.") from None


def main(argv=None):
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("app", type=Path, help="Pasta HypouKMP.app já compilada; não abre o aplicativo.")
    parser.add_argument("--approved-host", required=True, help="Hostname isolado aprovado independentemente pelo responsável.")
    parser.add_argument("--platform", choices=("iPhoneSimulator", "iPhoneOS"), required=True)
    parser.add_argument("--mode", choices=("otp", "preview-links"), default="otp")
    parser.add_argument("--require-capability", action="append", default=[],
                        choices=("push", "apple-login", "universal-links"))
    parser.add_argument("--approved-team-id")
    parser.add_argument("--approved-app-id")
    parser.add_argument("--approved-link-host", action="append", default=[])
    args = parser.parse_args(argv)
    try:
        with (args.app / "Info.plist").open("rb") as f:
            info = plistlib.load(f)
    except (OSError, ValueError, TypeError, plistlib.InvalidFileException, ExpatError, OverflowError, RecursionError):
        # Do not include exceptions with path/content details in stdout/stderr.
        print("Falha: não foi possível ler Info.plist do artefato.", file=sys.stderr)
        return 1
    try:
        check_bundle(info, args.approved_host, args.platform, args.mode)
        if args.require_capability:
            require(args.platform == "iPhoneOS", "Capacidades assinadas exigem um build para iPhone físico.")
            if "push" in args.require_capability:
                require(info.get("HypouStagingPushEnabled") == "YES",
                        "Push de homologação não está ativado neste artefato.")
            check_device_entitlements(signed_entitlements(args.app), info["CFBundleIdentifier"],
                                      args.require_capability, args.approved_team_id,
                                      args.approved_app_id, args.approved_link_host)
        else:
            require(not (args.approved_team_id or args.approved_app_id or args.approved_link_host),
                    "As opções de assinatura exigem pelo menos uma capacidade.")
    except ValueError as e:
        # All messages above are constant; no values taken from a plist are printed.
        print(f"Falha: {e}", file=sys.stderr)
        return 1
    print("Configuração local consistente. Homologação real ainda não comprovada.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
