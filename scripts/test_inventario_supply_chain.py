import base64
import io
import json
from pathlib import Path
import subprocess
import shutil
import sys
import tempfile
import unittest
import zipfile

from inventario_supply_chain import (FILES, ROOT, InventarioInvalido, inventory, jar_inventory, npm_inventory)


class SupplyChainTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "frontend").mkdir()
        self.package = json.loads((ROOT / "frontend/package.json").read_text())
        self.lock = json.loads((ROOT / "frontend/package-lock.json").read_text())

    def write_npm(self):
        (self.root / "frontend/package.json").write_text(json.dumps(self.package))
        (self.root / "frontend/package-lock.json").write_text(json.dumps(self.lock))

    def test_inventario_real_deterministico_e_entrypoint(self):
        a = inventory(ROOT)
        b = inventory(ROOT)
        self.assertEqual(a, b)
        self.assertGreater(len(a["npm_lock"]), 0)
        self.assertIsNone(a["maven_empacotado"])
        self.assertGreater(len(a["maven_declarado"]["dependencias_diretas"]), 0)
        self.assertTrue(any(x["referencia"].startswith("koalaman/shellcheck:")
                            for x in a["imagens_declaradas"]))
        self.assertTrue(a["actions_declaradas"])
        dest = self.root / "inventory.json"
        result = subprocess.run([sys.executable, str(ROOT / "scripts/inventario_supply_chain.py"),
                                 "--exigir-actions-fixas", "--saida", str(dest)],
                                capture_output=True, check=True, text=True)
        self.assertIn("Inventário gerado:", result.stdout)
        self.assertEqual(json.loads(dest.read_text()), a)

    def test_entrypoint_recusa_action_mutavel(self):
        # Reproduz o checkout mínimo no temporário, sem editar o workflow real.
        for name in (*FILES, "scripts/inventario_supply_chain.py"):
            dest = self.root / name
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(ROOT / name, dest)
        workflow = self.root / ".github/workflows/ci.yml"
        workflow.write_text("jobs:\n  teste:\n    steps:\n"
                            "      - uses: actions/checkout@v6\n")
        cli = [sys.executable, str(self.root / "scripts/inventario_supply_chain.py")]
        result = subprocess.run([*cli, "--exigir-actions-fixas"],
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, 1)
        self.assertIn("Actions sem SHA", result.stderr)
        self.assertEqual(result.stdout, "")
        # Inventário sem a regra continua útil na auditoria de um checkout antigo.
        result = subprocess.run(cli, capture_output=True, text=True, check=True)
        self.assertFalse(json.loads(result.stdout)["actions_declaradas"][0]["commit_fixo"])

    def test_lock_base(self):
        self.write_npm()
        self.assertTrue(npm_inventory(self.root))

    def test_manifesto_divergente(self):
        self.package["dependencies"]["next"] = "99.0.0"
        self.write_npm()
        with self.assertRaisesRegex(InventarioInvalido, "divergentes"):
            npm_inventory(self.root)

    def test_dependencia_direta_nao_fixada(self):
        self.package["dependencies"]["next"] = "^16.5.0"
        self.lock["packages"][""]["dependencies"]["next"] = "^16.5.0"
        self.write_npm()
        with self.assertRaisesRegex(InventarioInvalido, "versão exata"):
            npm_inventory(self.root)

    def test_origem_incorreta_ou_tarball_trocado(self):
        original = self.lock["packages"]["node_modules/next"]["resolved"]
        for bad in ("http://registry.npmjs.org/next/-/next-16.5.0.tgz",
                    original + "?token=NAO_REGISTRAR",
                    "https://registry.npmjs.org/other/-/other-16.5.0.tgz",
                    "https://registry.npmjs.org.evil.invalid/next/-/next-16.5.0.tgz"):
            with self.subTest(bad=bad):
                self.lock["packages"]["node_modules/next"]["resolved"] = bad
                self.write_npm()
                with self.assertRaisesRegex(InventarioInvalido, "origem HTTPS"):
                    npm_inventory(self.root)

    def test_hash_malformado(self):
        for bad in ("", "sha1-abc", "sha512-%%%%", "sha512-" + base64.b64encode(b"a").decode()):
            with self.subTest(bad=bad):
                self.lock["packages"]["node_modules/next"]["integrity"] = bad
                self.write_npm()
                with self.assertRaisesRegex(InventarioInvalido, "hash SHA-512"):
                    npm_inventory(self.root)

    def test_jar_inclusao_e_hash(self):
        metadata = io.BytesIO()
        with zipfile.ZipFile(metadata, "w") as lib:
            lib.writestr("META-INF/maven/org.exemplo/fake/pom.properties",
                         "groupId=org.exemplo\nartifactId=fake\nversion=1.2.3\n")
            lib.writestr("arquivo-ignorado.txt", "NAO_REGISTRAR")
        artifact = self.root / "test.jar"
        with zipfile.ZipFile(artifact, "w") as jar:
            jar.writestr("BOOT-INF/lib/fake-1.2.3.jar", metadata.getvalue())
            jar.writestr("BOOT-INF/classes/application.properties", "NAO_REGISTRAR")
        result = jar_inventory(artifact)
        self.assertEqual(result["bibliotecas"][0]["coordenadas"][0]["artifactId"], "fake")
        self.assertEqual(len(result["bibliotecas"][0]["sha256"]), 64)
        self.assertNotIn("NAO_REGISTRAR", json.dumps(result))

    def test_jar_invalido_e_entrada_externa(self):
        jar = self.root / "test.jar"
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr("A.class", "not a jar")
        with self.assertRaisesRegex(InventarioInvalido, "sem bibliotecas"):
            jar_inventory(jar)
        bad = subprocess.run([sys.executable, str(ROOT / "scripts/inventario_supply_chain.py"),
                              "--jar", str(jar)], capture_output=True, text=True)
        self.assertEqual(bad.returncode, 1)
        self.assertIn("backend/target", bad.stderr)


if __name__ == "__main__":
    unittest.main()
