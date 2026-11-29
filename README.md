# progressbar-jsf

Aplicação web **Jakarta Faces 4.1 + PrimeFaces 16** executando em **Java 25 LTS** e **Apache Tomcat 11**, demonstrando o uso de barra de progresso AJAX (`p:progressBar`) sincronizada com atualização periódica de status (`p:poll`) dentro de um diálogo modal (`p:dialog`).

---

## O que o projeto faz

A aplicação simula operações demoradas no servidor sobre um lote configurável de notas (entre `1` e `1000`, padrão `100`), exibindo o progresso em tempo real para o usuário:

1. **Tela inicial (`/progressbar-jsf/`):** apresenta o campo **Quantidade de Notas** e dois botões: **Processar Notas** e **Processar Notas (com erro)**.
2. **Processar Notas:** abre um diálogo modal bloqueante contendo a barra de progresso (`0%` a `100%`) e o texto dinâmico da nota em processamento. Ao finalizar, fecha o modal, exibe mensagem de sucesso (`p:messages`) e lista todas as notas geradas em uma tabela paginada (`p:dataTable`).
3. **Cancelar Notas:** após o processamento, o botão **Cancelar Notas** fica visível. Ao acioná-lo, o diálogo de progresso acompanha o cancelamento de cada nota, limpa a lista e retorna à tela inicial com mensagem de confirmação.
4. **Processar Notas (com erro):** simula uma falha controlada na metade do lote (`quantidadeNotas / 2`), limpa as notas parciais, fecha o diálogo e exibe uma mensagem de erro (`SEVERITY_ERROR`) com detalhes da falha.

---

## Estrutura do projeto

```text
progressbar-jsf/
├── pom.xml                                                 # Manifesto Maven (Java 25, Jakarta EE 11, PrimeFaces 16, testes)
├── Dockerfile                                              # Build multi-stage (maven:3.9-eclipse-temurin-25 -> tomcat:11-jre25)
├── compose.yaml                                            # Stack Docker Compose compatível com Kiri (Windows/WSL 2 e Linux)
├── .dockerignore                                           # Exclusões do contexto de build Docker
├── .gitignore                                              # Exclusões Git (target/, IDEs, logs, arquivos de SO)
├── scripts/
│   ├── setup-env.ps1                                       # Setup/validação idempotente de JDK 25 e Kiri no Windows
│   └── setup-env.sh                                        # Setup/validação idempotente de JDK 25 e Kiri no Linux (LF)
└── src/
    ├── main/
    │   ├── java/com/deividnn/progressbar/jsf/
    │   │   └── ExemploBean.java                            # Bean CDI @Named @ViewScoped com controle de progresso e ações
    │   └── webapp/
    │       ├── index.xhtml                                 # Página Facelets com p:progressBar, p:poll, p:dialog e p:dataTable
    │       ├── META-INF/context.xml                        # Contexto Tomcat (/progressbar-jsf) + registro JNDI do BeanManager (Weld)
    │       └── WEB-INF/
    │           ├── web.xml                                 # Descritor Servlet 6.1 + FacesServlet (*.jsf)
    │           └── beans.xml                               # Descritor CDI 4.1 (bean-discovery-mode="annotated")
    └── test/
        └── java/com/deividnn/progressbar/jsf/
            ├── ExemploBeanTest.java                        # Testes unitários (JUnit 5 + Mockito)
            └── ProgressBarIT.java                          # Testes integrados E2E (Tomcat 11 embarcado + HtmlUnit)
```

---

## Tecnologias e versões

| Componente | Tecnologia / Artefato | Versão |
| :--- | :--- | :--- |
| **Runtime** | Java LTS (Eclipse Temurin) | `25` |
| **Container Engine** | [Kiri](https://runkiri.com/) (`docker` CLI + BuildKit) | última estável |
| **Servidor de Aplicação** | Apache Tomcat (`tomcat:11-jre25` / `tomcat-embed-*`) | `11.0.29` |
| **Especificação Web** | `jakarta.platform:jakarta.jakartaee-web-api` (Servlet 6.1) | `11.0.0` |
| **Jakarta Faces** | Eclipse Mojarra (`org.glassfish:jakarta.faces`) | `4.1.21` |
| **Componentes UI** | PrimeFaces (`org.primefaces:primefaces`) | `16.0.3` |
| **Provedor CDI** | JBoss Weld (`org.jboss.weld.servlet:weld-servlet-shaded`) | `6.0.4.Final` |
| **Build** | Apache Maven (`maven:3.9-eclipse-temurin-25`) | `3.9.x` |
| **Maven Plugins** | `compiler` `3.16.0`, `war` `3.5.1`, `surefire` `3.6.1`, `failsafe` `3.6.1` | — |
| **Testes Unitários** | JUnit Jupiter (`junit-bom`) + Mockito | `5.13.1` / `5.25.0` |
| **Testes Integrados** | Tomcat 11 Embarcado + HtmlUnit (`org.htmlunit:htmlunit`) | `11.0.29` / `5.6.0` |

---

## Pré-requisitos e setup automático

Os scripts abaixo instalam (caso ausentes) e validam o **JDK 25 LTS** e o **Kiri** ([runkiri.com](https://runkiri.com/)):

### Windows (PowerShell)

```powershell
# Instalar e validar JDK 25 + Kiri
.\scripts\setup-env.ps1

# Apenas revalidar sem instalar
.\scripts\setup-env.ps1 -SkipInstall
```

### Linux (Bash)

```bash
# Instalar e validar OpenJDK 25 + Kiri
chmod +x scripts/setup-env.sh
./scripts/setup-env.sh

# Apenas revalidar sem instalar
./scripts/setup-env.sh --skip-install
```

---

## Como executar localmente com Kiri

O `Dockerfile` reutiliza as imagens oficiais `maven:3.9-eclipse-temurin-25` e `tomcat:11-jre25`, aproveitando automaticamente o cache local de camadas do Kiri compartilhado com outras aplicações Jakarta Faces.

```powershell
# 1. Selecionar o contexto do Kiri
docker context use kiri

# 2. Construir a imagem e iniciar o container em segundo plano
docker compose up -d --build

# 3. Verificar o status (aguardar "Up ... (healthy)")
docker compose ps
```

- **URL de acesso:** [http://localhost:8080/progressbar-jsf/](http://localhost:8080/progressbar-jsf/)
- **Trocar a porta do host** (útil caso outra aplicação JSF esteja usando a porta `8080`):
  ```powershell
  $env:APP_PORT="8081"; docker compose up -d
  ```
- **Visualizar logs do Tomcat:**
  ```powershell
  docker compose logs -f
  ```
- **Parar e remover o container:**
  ```powershell
  docker compose down
  ```

### Roteiro de teste manual no navegador

1. Acesse `http://localhost:8080/progressbar-jsf/`.
2. Altere **Quantidade de Notas** para `10` e clique em **Processar Notas**.
3. Observe o diálogo modal com a mensagem de progresso e a barra avançando até `100%`.
4. Confirme a mensagem `"Todas as 10 notas foram processadas."` e a exibição das 10 notas na tabela.
5. Clique em **Cancelar Notas** e confirme a limpeza da lista e a mensagem `"Todas as 10 notas foram canceladas."`.
6. Informe `10` novamente e clique em **Processar Notas (com erro)** para validar a interrupção controlada na nota `5` e a mensagem de erro exibida na tela.

---

## Como executar os testes

### Com Maven instalado localmente (JDK 25)

```bash
# Apenas testes unitários (*Test)
mvn test

# Testes unitários + empacotamento WAR + testes integrados E2E (*IT)
mvn clean verify
```

### Reaproveitando o container Maven do Kiri (sem precisar instalar Maven localmente)

```powershell
# Apenas testes unitários
docker run --rm -v "${PWD}:/workspace" -v maven-repo:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-25 mvn test -B

# Suíte completa (unitários + integrados em Tomcat 11 embarcado + HtmlUnit)
docker run --rm -v "${PWD}:/workspace" -v maven-repo:/root/.m2 -w /workspace maven:3.9-eclipse-temurin-25 mvn clean verify -B
```
