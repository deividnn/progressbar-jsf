package com.deividnn.progressbar.jsf;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.scan.StandardJarScanner;
import org.htmlunit.BrowserVersion;
import org.htmlunit.NicelyResynchronizingAjaxController;
import org.htmlunit.WebClient;
import org.htmlunit.html.HtmlButton;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes integrados ponta a ponta (E2E) executando o arquivo WAR real em um
 * Apache Tomcat 11 embarcado com CDI (Weld) e cliente HtmlUnit com JavaScript/AJAX habilitado.
 */
@Timeout(60)
class ProgressBarIT {

    // Context path configurado para a aplicação
    private static final String CONTEXT_PATH = "/progressbar-jsf";

    // Instância do Apache Tomcat 11 embarcado compartilhada pelos testes integrados
    private static Tomcat tomcat;

    // Diretório temporário usado como baseDir do Tomcat embarcado
    private static Path tomcatBaseDir;

    // URL base com a porta aleatória alocada pelo Tomcat
    private static String baseUrl;

    /**
     * Inicializa o Tomcat 11 embarcado em porta aleatória (0), habilita JNDI para o
     * BeanManager do Weld e implanta o WAR recém-empacotado.
     */
    @BeforeAll
    static void iniciarServidor() throws Exception {
        String warPath = System.getProperty("war.path", "target/progressbar-jsf.war");
        File warFile = new File(warPath).getAbsoluteFile();
        assertTrue(warFile.exists(), "Arquivo WAR não encontrado em: " + warFile);

        tomcatBaseDir = Files.createTempDirectory("tomcat-progressbar-it-");
        // Cria o diretório webapps exigido pelo Tomcat embarcado ao expandir o arquivo WAR
        Files.createDirectories(tomcatBaseDir.resolve("webapps"));
        tomcat = new Tomcat();
        tomcat.setBaseDir(tomcatBaseDir.toString());
        tomcat.setPort(0);
        // Habilita JNDI para permitir a resolução do recurso BeanManager definido em META-INF/context.xml
        tomcat.enableNaming();
        tomcat.getConnector();

        Context context = tomcat.addWebapp(CONTEXT_PATH, warFile.getAbsolutePath());
        context.setReloadable(false);
        // Evita escanear o classpath de testes (HtmlUnit/JUnit/Mockito), restringindo ao WAR
        if (context.getJarScanner() instanceof StandardJarScanner jarScanner) {
            jarScanner.setScanClassPath(false);
            jarScanner.setScanManifest(false);
        }

        tomcat.start();
        int porta = tomcat.getConnector().getLocalPort();
        baseUrl = "http://localhost:" + porta + CONTEXT_PATH + "/";
    }

    /**
     * Encerra o Tomcat embarcado e remove o diretório temporário criado para a execução.
     */
    @AfterAll
    static void pararServidor() throws Exception {
        if (tomcat != null) {
            tomcat.stop();
            tomcat.destroy();
        }
        if (tomcatBaseDir != null && Files.exists(tomcatBaseDir)) {
            try (Stream<Path> walk = Files.walk(tomcatBaseDir)) {
                walk.sorted(Comparator.reverseOrder())
                        .forEach(path -> {
                            try {
                                Files.deleteIfExists(path);
                            } catch (IOException ignored) {
                                // Melhor esforço na limpeza de arquivos temporários no Windows
                            }
                        });
            }
        }
    }

    /**
     * Cria um {@link WebClient} do HtmlUnit configurado com JavaScript e AJAX sincronizado.
     *
     * @return cliente web pronto para interação com páginas PrimeFaces
     */
    private WebClient criarWebClient() {
        WebClient webClient = new WebClient(BrowserVersion.CHROME);
        webClient.getOptions().setJavaScriptEnabled(true);
        webClient.getOptions().setCssEnabled(false);
        webClient.getOptions().setThrowExceptionOnScriptError(false);
        webClient.getOptions().setThrowExceptionOnFailingStatusCode(false);
        webClient.setAjaxController(new NicelyResynchronizingAjaxController());
        return webClient;
    }

    /**
     * Valida o carregamento inicial da aplicação (HTTP 200), título e componentes visíveis.
     */
    @Test
    void deveCarregarPaginaInicialComStatus200() throws Exception {
        try (WebClient webClient = criarWebClient()) {
            HtmlPage page = webClient.getPage(baseUrl);

            assertEquals(200, page.getWebResponse().getStatusCode());
            assertEquals("Exemplo ProgressBar do PrimeFaces", page.getTitleText());

            HtmlInput inputQtd = page.getHtmlElementById("form:qtd");
            assertEquals("100", inputQtd.getValue());
            assertNotNull(page.getElementById("form:btnProcessar"));
            assertNotNull(page.getElementById("form:btnProcessarErro"));
            assertNull(page.getElementById("form:btnCancelar"));
            assertNull(page.getElementById("form:lista"));
        }
    }

    /**
     * Valida o fluxo completo de processar notas via AJAX, exibir a tabela e depois cancelar as notas.
     */
    @Test
    void deveProcessarECancelarNotasViaAjax() throws Exception {
        try (WebClient webClient = criarWebClient()) {
            HtmlPage page = webClient.getPage(baseUrl);

            HtmlInput inputQtd = page.getHtmlElementById("form:qtd");
            inputQtd.setValue("5");

            HtmlButton btnProcessar = page.getHtmlElementById("form:btnProcessar");
            page = btnProcessar.click();
            webClient.waitForBackgroundJavaScript(10_000);

            String textoProcessado = page.asNormalizedText();
            assertTrue(textoProcessado.contains("Todas as 5 notas foram processadas."),
                    "Mensagem de sucesso esperada não encontrada: " + textoProcessado);
            assertTrue(textoProcessado.contains("5 Notas Processadas"));
            assertTrue(textoProcessado.contains("nota1"));
            assertTrue(textoProcessado.contains("nota5"));
            assertNotNull(page.getElementById("form:btnCancelar"));

            // Agora executa o cancelamento das notas processadas
            HtmlButton btnCancelar = page.getHtmlElementById("form:btnCancelar");
            page = btnCancelar.click();
            webClient.waitForBackgroundJavaScript(10_000);

            String textoCancelado = page.asNormalizedText();
            assertTrue(textoCancelado.contains("Todas as 5 notas foram canceladas."),
                    "Mensagem de cancelamento esperada não encontrada: " + textoCancelado);
            assertNotNull(page.getElementById("form:qtd"));
            assertNull(page.getElementById("form:lista"));
        }
    }

    /**
     * Valida o fluxo de erro simulado: a operação falha na metade, exibe mensagem de erro e não lista notas.
     */
    @Test
    void deveExibirMensagemDeErroAoSimularFalha() throws Exception {
        try (WebClient webClient = criarWebClient()) {
            HtmlPage page = webClient.getPage(baseUrl);

            HtmlInput inputQtd = page.getHtmlElementById("form:qtd");
            inputQtd.setValue("4");

            HtmlButton btnErro = page.getHtmlElementById("form:btnProcessarErro");
            page = btnErro.click();
            webClient.waitForBackgroundJavaScript(10_000);

            String texto = page.asNormalizedText();
            assertTrue(texto.contains("Erro ao processar notas na nota 2."),
                    "Mensagem de erro esperada não encontrada: " + texto);
            assertFalse(texto.contains("Notas Processadas"));
            assertNull(page.getElementById("form:lista"));
        }
    }
}
