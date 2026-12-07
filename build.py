from __future__ import annotations

import logging
import shutil
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
    datefmt="%H:%M:%S",
)
log = logging.getLogger("pipeline")

ROOT_DIR = Path(__file__).resolve().parent

SERVICES = [
    "order-service",
    "orchestrator-service",
    "product-validation-service",
    "payment-service",
    "inventory-service",
]


def resolve_gradle_command(service_dir: Path) -> list[str]:
    """Resolve o executável do Gradle (Wrapper local, Wrapper na raiz ou global)."""
    is_windows = sys.platform.startswith("win")
    wrapper_name = "gradlew.bat" if is_windows else "./gradlew"

    local_wrapper = service_dir / wrapper_name
    if local_wrapper.exists():
        return [str(local_wrapper)]

    root_wrapper = ROOT_DIR / wrapper_name
    if root_wrapper.exists():
        return [str(root_wrapper)]

    global_gradle = shutil.which("gradle")
    if global_gradle:
        return [global_gradle]

    raise FileNotFoundError(
        f"Nenhum executável Gradle encontrado ({wrapper_name} ou 'gradle' no PATH)."
    )


def build_service(service: str) -> str:
    """Compila um microsserviço isoladamente e falha rápido em caso de erro."""
    service_dir = ROOT_DIR / service
    if not service_dir.is_dir():
        raise FileNotFoundError(f"Diretório não encontrado: {service_dir}")

    gradle_cmd = resolve_gradle_command(service_dir)
    cmd = [*gradle_cmd, "build", "-x", "test"]

    log.info("Iniciando build: %s", service)
    result = subprocess.run(
        cmd,
        cwd=service_dir,
        capture_output=True,
        text=True,
        shell=sys.platform.startswith("win"),
    )

    if result.returncode != 0:
        log.error("Falha no build de %s (código %s):\n%s", service, result.returncode, result.stderr or result.stdout)
        raise RuntimeError(f"Build falhou para '{service}'")

    log.info("Build concluído: %s", service)
    return service


def build_all_services(services: list[str], max_workers: int = 3) -> None:
    """Executa os builds em paralelo com pool controlado e fail-fast."""
    log.info("Compilando %d serviços (max_workers=%d)...", len(services), max_workers)

    with ThreadPoolExecutor(max_workers=max_workers) as executor:
        futures = {executor.submit(build_service, svc): svc for svc in services}
        for future in as_completed(futures):
            future.result()  # Propaga exceção imediatamente se algum falhar


def restart_compose_stack() -> None:
    """Derruba apenas os containers deste projeto e sobe novamente com build."""
    log.info("Derrubando containers anteriores do Compose...")
    subprocess.run(
        ["docker", "compose", "down", "--remove-orphans"],
        cwd=ROOT_DIR,
        check=True,
    )

    log.info("Construindo imagens e subindo containers...")
    subprocess.run(
        ["docker", "compose", "up", "--build", "-d"],
        cwd=ROOT_DIR,
        check=True,
    )


def main() -> int:
    try:
        log.info("Pipeline iniciado em %s", ROOT_DIR)
        build_all_services(SERVICES, max_workers=3)
        restart_compose_stack()
        log.info("Pipeline finalizado com sucesso!")
        return 0
    except Exception as exc:
        log.critical("Pipeline abortado: %s", exc)
        return 1


if __name__ == "__main__":
    sys.exit(main())