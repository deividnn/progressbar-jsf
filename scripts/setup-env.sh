#!/usr/bin/env bash
# Script idempotente para instalar e validar JDK 25 LTS e Kiri (https://runkiri.com/) no Linux.
# Suporta o parâmetro --skip-install para apenas revalidar o ambiente existente.

set -euo pipefail

SKIP_INSTALL=false
for arg in "$@"; do
  case "$arg" in
    --skip-install)
      SKIP_INSTALL=true
      ;;
    *)
      echo "Parâmetro desconhecido: $arg" >&2
      echo "Uso: $0 [--skip-install]" >&2
      exit 1
      ;;
  esac
done

# Detecta a arquitetura do sistema no formato esperado pelo manifesto do Kiri
detect_arch() {
  local machine
  machine="$(uname -m)"
  case "$machine" in
    x86_64|amd64) echo "x86_64" ;;
    aarch64|arm64) echo "arm64" ;;
    *)
      echo "Arquitetura não suportada: $machine" >&2
      exit 1
      ;;
  esac
}

# Detecta o gerenciador de pacotes disponível na distribuição Linux
detect_pkg_manager() {
  if command -v apt-get >/dev/null 2>&1; then
    echo "apt"
  elif command -v dnf >/dev/null 2>&1; then
    echo "dnf"
  elif command -v yum >/dev/null 2>&1; then
    echo "yum"
  elif command -v zypper >/dev/null 2>&1; then
    echo "zypper"
  else
    echo "none"
  fi
}

# Verifica se o Java 25 já está instalado
has_jdk25() {
  if command -v java >/dev/null 2>&1; then
    java -version 2>&1 | grep -qE 'version "25(\.|")'
  else
    return 1
  fi
}

# Instala o OpenJDK 25 utilizando o gerenciador de pacotes da distribuição
ensure_jdk25() {
  echo "==> Verificando OpenJDK 25 LTS..."
  if has_jdk25; then
    echo "OK: JDK 25 já instalado."
    java -version
    return 0
  fi

  if [ "$SKIP_INSTALL" = true ]; then
    echo "ERRO: JDK 25 não encontrado (executado com --skip-install)." >&2
    exit 1
  fi

  local pm
  pm="$(detect_pkg_manager)"
  case "$pm" in
    apt)
      sudo apt-get update
      sudo apt-get install -y openjdk-25-jdk curl
      ;;
    dnf)
      sudo dnf install -y java-25-openjdk-devel curl
      ;;
    yum)
      sudo yum install -y java-25-openjdk-devel curl
      ;;
    zypper)
      sudo zypper --non-interactive install java-25-openjdk-devel curl
      ;;
    *)
      echo "Gerenciador de pacotes não suportado. Instale o OpenJDK 25 manualmente." >&2
      exit 1
      ;;
  esac

  java -version
}

# Consulta https://runkiri.com/downloads.js e instala o pacote .deb ou .rpm do Kiri
ensure_kiri() {
  echo ""
  echo "==> Verificando Kiri (Docker CLI + contexto kiri)..."
  if command -v docker >/dev/null 2>&1 && docker context ls --format '{{.Name}}' 2>/dev/null | grep -qx 'kiri'; then
    echo "OK: Kiri já instalado e configurado."
    docker --version
    docker context ls
    return 0
  fi

  if [ "$SKIP_INSTALL" = true ]; then
    echo "ERRO: Kiri não encontrado ou contexto 'kiri' ausente (executado com --skip-install)." >&2
    exit 1
  fi

  local arch pm pkg_key ext url tmp_file
  arch="$(detect_arch)"
  pm="$(detect_pkg_manager)"

  case "$pm" in
    apt)
      pkg_key="linux-deb-${arch}"
      ext="deb"
      ;;
    dnf|yum|zypper)
      pkg_key="linux-rpm-${arch}"
      ext="rpm"
      ;;
    *)
      echo "Gerenciador de pacotes não suportado para instalação automática do Kiri." >&2
      exit 1
      ;;
  esac

  echo "Consultando manifesto oficial do Kiri para ${pkg_key}..."
  url="$(curl -fsSL https://runkiri.com/downloads.js | grep -Eo "https://[^\"']*${pkg_key}[^\"']*\.${ext}" | head -n 1 || true)"
  if [ -z "$url" ]; then
    echo "Não foi possível localizar o pacote ${pkg_key}.${ext} em https://runkiri.com/downloads.js." >&2
    exit 1
  fi

  tmp_file="/tmp/kiri.${ext}"
  echo "Baixando ${url}..."
  curl -fsSL "$url" -o "$tmp_file"

  case "$pm" in
    apt)
      sudo apt-get install -y "$tmp_file"
      ;;
    dnf)
      sudo dnf install -y "$tmp_file"
      ;;
    yum)
      sudo yum localinstall -y "$tmp_file"
      ;;
    zypper)
      sudo zypper --non-interactive install --allow-unsigned-rpm "$tmp_file"
      ;;
  esac

  rm -f "$tmp_file"
  docker --version
  docker context ls
}

ensure_jdk25
ensure_kiri
echo ""
echo "Ambiente Linux validado com sucesso!"
