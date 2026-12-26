"""Inspect a built Debug app's configuration before authorized staging use.

This is a local consistency gate only: no network, key disclosure, signing,
simulator installation, or proof that the named project is actually isolated.
"""
from argparse import ArgumentParser
from pathlib import Path
import plistlib
import re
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


def main(argv=None):
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("app", type=Path, help="Pasta HypouKMP.app já compilada; não abre o aplicativo.")
    parser.add_argument("--approved-host", required=True, help="Hostname isolado aprovado independentemente pelo responsável.")
    parser.add_argument("--platform", choices=("iPhoneSimulator", "iPhoneOS"), required=True)
    parser.add_argument("--mode", choices=("otp", "preview-links"), default="otp")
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
    except ValueError as e:
        # All messages above are constant; no values taken from a plist are printed.
        print(f"Falha: {e}", file=sys.stderr)
        return 1
    print("Configuração local consistente. Homologação real ainda não comprovada.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
