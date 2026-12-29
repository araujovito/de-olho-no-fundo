#!/usr/bin/env python3
"""Inventário local determinístico; não consulta rede, não é scanner CVE nem SBOM completo."""
import argparse
import base64
import binascii
import hashlib
import io
import json
from pathlib import Path
import re
import sys
from urllib.parse import urlsplit
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
ATOM = re.compile(r"[A-Za-z0-9_.+@/:-]+")
VERSION = re.compile(r"\d+\.\d+\.\d+(?:[-+][A-Za-z0-9.+-]+)?")
NPM_PATH = re.compile(r"node_modules/(?:@[a-z0-9._-]+/)?[a-z0-9._-]+(?:/node_modules/(?:@[a-z0-9._-]+/)?[a-z0-9._-]+)*")
IMAGE_REF = re.compile(r"[A-Za-z0-9_./-]+(?::[A-Za-z0-9_.-]+)?(?:@sha256:[0-9a-f]{64})?")
ACTION_REF = re.compile(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*@[A-Za-z0-9_.-]+")
FILES = (
    "backend/pom.xml", "frontend/package.json", "frontend/package-lock.json",
    "backend/Dockerfile", "infra/frontend.Dockerfile", "compose.yaml", "compose.aws.yaml",
    ".github/workflows/ci.yml", ".github/workflows/deploy.yml",
)


class InventarioInvalido(ValueError):
    pass


def atom(value):
    if not isinstance(value, str) or not ATOM.fullmatch(value):
        raise InventarioInvalido("metadado de dependência inválido")
    return value


def sha256(blob):
    return hashlib.sha256(blob).hexdigest()


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def npm_inventory(root):
    package = read_json(root / "frontend/package.json")
    lock = read_json(root / "frontend/package-lock.json")
    entries = lock.get("packages")
    if (lock.get("lockfileVersion") != 3 or not isinstance(entries, dict)
            or not isinstance(entries.get(""), dict)):
        raise InventarioInvalido("esperado package-lock npm v3")
    locked_root = entries[""]
    for key in ("name", "version", "dependencies", "devDependencies", "optionalDependencies",
                "peerDependencies", "engines"):
        if package.get(key) != locked_root.get(key):
            raise InventarioInvalido("package.json e raiz do package-lock divergentes")
    for category in ("dependencies", "devDependencies", "optionalDependencies", "peerDependencies"):
        for name, version in package.get(category, {}).items():
            item = entries.get("node_modules/" + name)
            if (not isinstance(version, str) or not VERSION.fullmatch(version)
                    or not isinstance(item, dict) or item.get("version") != version):
                raise InventarioInvalido("dependência direta sem versão exata no lockfile")
    result = []
    for path, item in sorted(entries.items()):
        if not path:
            continue
        if (not isinstance(item, dict) or not NPM_PATH.fullmatch(path)
                or item.get("link") or not isinstance(item.get("version"), str)
                or not VERSION.fullmatch(item["version"])):
            raise InventarioInvalido("entrada npm não fixada no lockfile")
        url = urlsplit(item.get("resolved", ""))
        name = path.rsplit("node_modules/", 1)[-1]
        tarball = f"/{name}/-/{name.split('/')[-1]}-{item['version']}.tgz"
        if (url.scheme != "https" or url.netloc != "registry.npmjs.org"
                or url.path != tarball or url.query or url.fragment):
            raise InventarioInvalido("tarball npm fora da origem HTTPS permitida")
        integrity = item.get("integrity", "")
        try:
            valid_hash = (isinstance(integrity, str) and integrity.startswith("sha512-")
                          and len(base64.b64decode(integrity[7:], validate=True)) == 64)
        except (binascii.Error, ValueError):
            valid_hash = False
        if not valid_hash:
            raise InventarioInvalido("hash SHA-512 npm ausente ou inválido")
        result.append({"caminho": path, "versao": item["version"], "integridade": integrity,
                       "dev": item.get("dev") is True, "opcional": item.get("optional") is True})
    return result


def maven_inventory(root):
    project = ET.parse(root / "backend/pom.xml").getroot()

    def coordinate(node, default_group=None):
        result = {"grupo": atom(node.findtext("m:groupId", default_group, NS)),
                  "artefato": atom(node.findtext("m:artifactId", namespaces=NS))}
        version = node.findtext("m:version", namespaces=NS)
        result["versao_declarada"] = atom(version) if version is not None else None
        return result

    deps = []
    for node in project.findall("m:dependencies/m:dependency", NS):
        item = coordinate(node)
        item["escopo"] = atom(node.findtext("m:scope", "compile", NS))
        deps.append(item)
    plugins = [coordinate(node, "org.apache.maven.plugins")
               for node in project.findall("m:build/m:plugins/m:plugin", NS)]
    return {"parent": coordinate(project.find("m:parent", NS)),
            "java": atom(project.findtext("m:properties/m:java.version", namespaces=NS)),
            "dependencias_diretas": sorted(deps, key=lambda x: (x["grupo"], x["artefato"])),
            "plugins_diretos": sorted(plugins, key=lambda x: (x["grupo"], x["artefato"]))}


def jar_inventory(path):
    """Inspeciona bibliotecas empacotadas, sem executar ou extrair código."""
    result = []
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        if len(names) != len(set(names)):
            raise InventarioInvalido("JAR contém entradas duplicadas")
        for name in sorted(names):
            if not name.startswith("BOOT-INF/lib/") or not name.endswith(".jar"):
                continue
            filename = name.removeprefix("BOOT-INF/lib/")
            if not re.fullmatch(r"[A-Za-z0-9_.+-]+\.jar", filename):
                raise InventarioInvalido("nome de biblioteca empacotada inválido")
            blob = archive.read(name)
            coordinates = []
            with zipfile.ZipFile(io.BytesIO(blob)) as lib:
                for info in sorted(lib.infolist(), key=lambda i: i.filename):
                    # O manifesto de dependências dentro de cada JAR é opcional.
                    if re.fullmatch(r"META-INF/maven/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/pom\.properties",
                                    info.filename) and info.file_size <= 16_384:
                        props = {}
                        for line in lib.read(info).decode("iso-8859-1").splitlines():
                            key, sep, value = line.partition("=")
                            if sep and key in {"groupId", "artifactId", "version"}:
                                props[key] = atom(value)
                        if len(props) == 3:
                            coordinates.append(props)
            result.append({"arquivo": filename, "sha256": sha256(blob),
                           "coordenadas": coordinates})
    if not result:
        raise InventarioInvalido("JAR esperado do Spring Boot sem bibliotecas empacotadas")
    return {"bibliotecas": result, "sha256_jar": sha256(path.read_bytes())}


def external_refs(root):
    images = []
    actions = []
    for name in FILES:
        if name.endswith("Dockerfile") or name.startswith("compose."):
            for line in (root / name).read_text(encoding="utf-8").splitlines():
                match = re.match(r"\s*(?:FROM\s+|image:\s*)([^\s#]+)", line)
                if match:
                    ref = match[1].strip('"\'')
                    if not IMAGE_REF.fullmatch(ref):
                        raise InventarioInvalido("referência de imagem sem formato literal")
                    if ref != "scratch":
                        images.append({"arquivo": name, "referencia": ref,
                                       "digest_fixo": "@sha256:" in ref})
        elif name.startswith(".github/workflows/"):
            for line in (root / name).read_text(encoding="utf-8").splitlines():
                match = re.match(r"\s*(?:-\s*)?uses:\s*([^\s#]+)", line)
                # As imagens de ferramentas de CI aparecem em comandos docker run.
                tool = re.search(r"\b(koalaman/shellcheck|rhysd/actionlint):([A-Za-z0-9_.-]+)", line)
                if match:
                    ref = match[1]
                    if not ACTION_REF.fullmatch(ref):
                        raise InventarioInvalido("referência de action sem formato literal")
                    actions.append({"arquivo": name, "referencia": ref,
                                    "commit_fixo": bool(re.fullmatch(r"[0-9a-f]{40}", ref.split("@")[1]))})
                elif tool and name.endswith("/ci.yml") and "docker run" in line:
                    images.append({"arquivo": name, "referencia": tool[0], "digest_fixo": False})
    return images, actions


def inventory(root, jar=None):
    images, actions = external_refs(root)
    return {"versao_formato": 1, "sha256_manifestos": {name: sha256((root / name).read_bytes())
                                                        for name in FILES},
            "npm_lock": npm_inventory(root), "maven_declarado": maven_inventory(root),
            "maven_empacotado": jar_inventory(jar) if jar else None,
            "imagens_declaradas": images, "actions_declaradas": actions}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", type=Path, help="JAR empacotado (opcional, obrigatório na CI)")
    parser.add_argument("--saida", type=Path, help="destino JSON; padrão stdout")
    parser.add_argument("--exigir-actions-fixas", action="store_true",
                        help="rejeitar referências externas mutáveis nos workflows inventariados")
    args = parser.parse_args()
    try:
        # O entrypoint só permite JAR no target do checkout, nunca arquivos externos.
        jar = args.jar.resolve() if args.jar else None
        if jar and (not jar.is_relative_to(ROOT / "backend/target") or jar.suffix != ".jar"):
            raise InventarioInvalido("JAR deve estar em backend/target")
        report = inventory(ROOT, jar)
        if args.exigir_actions_fixas and (not report["actions_declaradas"] or
                                       not all(x["commit_fixo"] for x in report["actions_declaradas"])):
            raise InventarioInvalido("há Actions sem SHA de commit fixo nos workflows inventariados")
        payload = json.dumps(report, ensure_ascii=False, sort_keys=True, indent=2) + "\n"
        if args.saida:
            args.saida.write_text(payload, encoding="utf-8")
            print("Inventário gerado: "
                  f"{len(report['npm_lock'])} entradas npm, "
                  f"{len(report['maven_declarado']['dependencias_diretas'])} dependências Maven declaradas, "
                  f"{len(report['maven_empacotado']['bibliotecas']) if jar else 'não medido'} bibliotecas empacotadas.")
        else:
            print(payload, end="")
    except InventarioInvalido as exc:
        print(f"Inventário recusado: {exc}", file=sys.stderr)
        return 1
    except (OSError, ValueError, TypeError, KeyError, AttributeError, ET.ParseError, zipfile.BadZipFile):
        print("Inventário recusado: entrada ausente, inválida ou não legível", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
