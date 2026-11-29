package com.deividnn.progressbar.jsf;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Testes unitários para {@link ExemploBean}, validando inicialização, processamento,
 * cancelamento, simulação de erro, validações de entrada e tratamento de interrupção.
 */
class ExemploBeanTest {

    // Instância do bean sob teste
    private ExemploBean bean;

    // Mock do FacesContext retornado por FacesContext.getCurrentInstance()
    private FacesContext facesContextMock;

    // Controlador de mock estático para FacesContext
    private MockedStatic<FacesContext> facesContextStatic;

    /**
     * Prepara o bean e o mock estático do FacesContext antes de cada teste.
     */
    @BeforeEach
    void setUp() {
        bean = new ExemploBean();
        bean.init();
        bean.setIntervaloAtualizacaoMs(0L);

        facesContextMock = mock(FacesContext.class);
        facesContextStatic = Mockito.mockStatic(FacesContext.class);
        facesContextStatic.when(FacesContext::getCurrentInstance).thenReturn(facesContextMock);
    }

    /**
     * Fecha o mock estático do FacesContext após cada teste para evitar vazamento entre testes.
     */
    @AfterEach
    void tearDown() {
        if (facesContextStatic != null) {
            facesContextStatic.close();
        }
        // Garante que nenhum teste deixe a flag de interrupção ativa na thread
        Thread.interrupted();
    }

    /**
     * Verifica se o método {@code @PostConstruct init()} configura os valores padrão esperados.
     */
    @Test
    void deveInicializarComValoresPadrao() {
        ExemploBean novoBean = new ExemploBean();
        novoBean.init();

        assertEquals(ExemploBean.QUANTIDADE_PADRAO, novoBean.getQuantidadeNotas());
        assertTrue(novoBean.getNotas().isEmpty());
        assertEquals(0, novoBean.getProgresso());
        assertEquals("", novoBean.getMensagem());
    }

    /**
     * Verifica o caminho feliz do processamento: gera exatamente {@code quantidadeNotas} itens
     * (sem erro off-by-one), reinicia o progresso ao final e publica mensagem INFO.
     */
    @Test
    void deveProcessarExatamenteQuantidadeInformada() {
        bean.setQuantidadeNotas(5);

        bean.processarNotas(ExemploBean.ACAO_PROCESSAR);

        assertEquals(List.of("nota1", "nota2", "nota3", "nota4", "nota5"), bean.getNotas());
        assertEquals(0, bean.getProgresso());
        assertEquals("", bean.getMensagem());

        FacesMessage mensagem = capturarMensagemEnviada();
        assertEquals(FacesMessage.SEVERITY_INFO, mensagem.getSeverity());
        assertEquals("Todas as 5 notas foram processadas.", mensagem.getSummary());
    }

    /**
     * Verifica o fluxo de cancelamento: limpa a lista de notas e publica mensagem INFO.
     */
    @Test
    void deveCancelarNotasELimparLista() {
        bean.setQuantidadeNotas(4);
        bean.processarNotas(ExemploBean.ACAO_PROCESSAR);
        Mockito.reset(facesContextMock);

        bean.processarNotas(ExemploBean.ACAO_CANCELAR);

        assertTrue(bean.getNotas().isEmpty());
        assertEquals(0, bean.getProgresso());

        FacesMessage mensagem = capturarMensagemEnviada();
        assertEquals(FacesMessage.SEVERITY_INFO, mensagem.getSeverity());
        assertEquals("Todas as 4 notas foram canceladas.", mensagem.getSummary());
    }

    /**
     * Verifica a simulação de erro na metade do lote: descarta as notas parciais e publica mensagem ERROR.
     */
    @Test
    void deveSimularErroNaMetadeELimparNotas() {
        bean.setQuantidadeNotas(6);

        bean.processarNotas(ExemploBean.ACAO_PROCESSAR_COM_ERRO);

        assertTrue(bean.getNotas().isEmpty());
        assertEquals(0, bean.getProgresso());

        FacesMessage mensagem = capturarMensagemEnviada();
        assertEquals(FacesMessage.SEVERITY_ERROR, mensagem.getSeverity());
        assertTrue(mensagem.getSummary().contains("Erro ao processar notas na nota 3."));
    }

    /**
     * Verifica que uma ação desconhecida gera aviso (WARN) sem criar notas.
     */
    @Test
    void deveAvisarQuandoAcaoForDesconhecida() {
        bean.setQuantidadeNotas(3);

        bean.processarNotas(99);

        assertTrue(bean.getNotas().isEmpty());
        FacesMessage mensagem = capturarMensagemEnviada();
        assertEquals(FacesMessage.SEVERITY_WARN, mensagem.getSeverity());
        assertTrue(mensagem.getSummary().contains("99"));
    }

    /**
     * Verifica que quantidades inválidas (nula ou menor que 1) são rejeitadas com mensagem WARN.
     */
    @Test
    void deveAvisarQuandoQuantidadeForInvalida() {
        bean.setQuantidadeNotas(0);

        bean.processarNotas(ExemploBean.ACAO_PROCESSAR);

        assertTrue(bean.getNotas().isEmpty());
        FacesMessage mensagem = capturarMensagemEnviada();
        assertEquals(FacesMessage.SEVERITY_WARN, mensagem.getSeverity());
    }

    /**
     * Verifica que uma interrupção durante o {@code Thread.sleep} restaura a flag de interrupção
     * da thread e envia mensagem ERROR ao usuário.
     */
    @Test
    void deveTratarInterrupcaoDeThreadRestaurandoFlag() {
        bean.setQuantidadeNotas(2);
        bean.setIntervaloAtualizacaoMs(500L);
        Thread.currentThread().interrupt();

        bean.processarNotas(ExemploBean.ACAO_PROCESSAR);

        assertTrue(Thread.interrupted(), "A flag de interrupção da thread deve ser restaurada.");
        FacesMessage mensagem = capturarMensagemEnviada();
        assertEquals(FacesMessage.SEVERITY_ERROR, mensagem.getSeverity());
    }

    /**
     * Verifica proteção contra valores nulos nos getters de estado do bean.
     */
    @Test
    void deveGarantirGettersNaoNulos() {
        bean.setProgresso(null);
        bean.setMensagem(null);
        bean.setNotas(null);

        assertEquals(0, bean.getProgresso());
        assertEquals("", bean.getMensagem());
        assertTrue(bean.getNotas().isEmpty());
    }

    /**
     * Captura a {@link FacesMessage} adicionada ao mock do {@link FacesContext}.
     *
     * @return mensagem capturada
     */
    private FacesMessage capturarMensagemEnviada() {
        ArgumentCaptor<FacesMessage> captor = ArgumentCaptor.forClass(FacesMessage.class);
        verify(facesContextMock).addMessage(isNull(), captor.capture());
        return captor.getValue();
    }
}
