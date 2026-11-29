package com.deividnn.progressbar.jsf;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Bean gerenciado por CDI com escopo de visão responsável por controlar o
 * processamento, cancelamento e simulação de erro de notas com atualização de
 * progresso em tempo real para o componente PrimeFaces {@code p:progressBar}.
 */
@Named("exemploBean")
@ViewScoped
public class ExemploBean implements Serializable {

    // Identificador de versão para serialização de beans em escopo de visão
    private static final long serialVersionUID = 1L;

    // Logger estruturado para registrar eventos e falhas de processamento
    private static final Logger LOGGER = Logger.getLogger(ExemploBean.class.getName());

    // Código da ação que processa todas as notas informadas com sucesso
    public static final int ACAO_PROCESSAR = 1;

    // Código da ação que cancela e limpa todas as notas processadas
    public static final int ACAO_CANCELAR = 2;

    // Código da ação que simula uma falha na metade do processamento das notas
    public static final int ACAO_PROCESSAR_COM_ERRO = 3;

    // Quantidade padrão de notas exibida inicialmente na tela
    public static final int QUANTIDADE_PADRAO = 100;

    // Tempo padrão de espera (em milissegundos) entre cada item para simular operação demorada
    public static final long INTERVALO_PADRAO_MS = 200L;

    // Nome da propriedade de sistema usada para ajustar o intervalo de espera (ex.: em testes integrados)
    public static final String PROPRIEDADE_INTERVALO_MS = "progressbar.delay.ms";

    // Percentual de conclusão (0 a 100) lido de forma concorrente pelo p:progressBar
    private volatile Integer progresso;

    // Texto de status atual lido de forma concorrente pelo p:poll
    private volatile String mensagem;

    // Quantidade de notas solicitada pelo usuário (entre 1 e 1000)
    private Integer quantidadeNotas;

    // Lista das notas atualmente processadas e exibidas na tabela
    private List<String> notas;

    // Intervalo de espera entre iterações (em milissegundos)
    private long intervaloAtualizacaoMs;

    /**
     * Inicializa o estado padrão do bean assim que a visão é criada pelo CDI.
     */
    @PostConstruct
    public void init() {
        notas = new ArrayList<>();
        quantidadeNotas = QUANTIDADE_PADRAO;
        progresso = 0;
        mensagem = "";
        intervaloAtualizacaoMs = resolverIntervaloAtualizacaoMs();
    }

    /**
     * Lê a propriedade de sistema {@code progressbar.delay.ms} caso exista e seja válida;
     * caso contrário, retorna o intervalo padrão de 200 ms.
     *
     * @return intervalo de espera em milissegundos (sempre maior ou igual a zero)
     */
    private long resolverIntervaloAtualizacaoMs() {
        String valor = System.getProperty(PROPRIEDADE_INTERVALO_MS);
        if (valor != null && !valor.isBlank()) {
            try {
                long parsed = Long.parseLong(valor.trim());
                if (parsed >= 0) {
                    return parsed;
                }
            } catch (NumberFormatException ex) {
                LOGGER.log(Level.WARNING, "Valor inválido para {0}: {1}. Usando padrão {2} ms.",
                        new Object[]{PROPRIEDADE_INTERVALO_MS, valor, INTERVALO_PADRAO_MS});
            }
        }
        return INTERVALO_PADRAO_MS;
    }

    /**
     * Adiciona uma mensagem ao contexto Jakarta Faces para exibição no componente {@code p:messages}.
     *
     * @param severidade nível de severidade da mensagem (INFO, WARN, ERROR)
     * @param texto      conteúdo textual exibido ao usuário
     */
    private void criarMensagem(FacesMessage.Severity severidade, String texto) {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context != null) {
            context.addMessage(null, new FacesMessage(severidade, texto, null));
        }
    }

    /**
     * Reinicia o percentual de progresso e limpa a mensagem de status da barra de progresso.
     */
    private void resetarProgresso() {
        progresso = 0;
        mensagem = "";
    }

    /**
     * Calcula o percentual concluído com base no item atual e aguarda o intervalo configurado.
     *
     * @param indiceAtual número da nota recém-processada (de 1 até {@code quantidadeNotas})
     * @throws InterruptedException caso a thread seja interrompida durante a espera simulada
     */
    private void atualizarProgresso(int indiceAtual) throws InterruptedException {
        progresso = (indiceAtual * 100) / quantidadeNotas;
        if (intervaloAtualizacaoMs > 0) {
            Thread.sleep(intervaloAtualizacaoMs);
        }
    }

    /**
     * Executa a ação solicitada sobre as notas, atualizando o progresso a cada iteração.
     *
     * @param acao código da operação:
     *             {@value #ACAO_PROCESSAR} para processar notas,
     *             {@value #ACAO_CANCELAR} para cancelar notas,
     *             {@value #ACAO_PROCESSAR_COM_ERRO} para simular erro na metade do processamento
     */
    public void processarNotas(int acao) {
        if (quantidadeNotas == null || quantidadeNotas < 1) {
            criarMensagem(FacesMessage.SEVERITY_WARN, "Informe uma quantidade válida de notas.");
            return;
        }

        try {
            resetarProgresso();
            switch (acao) {
                case ACAO_PROCESSAR -> {
                    // Processa exatamente a quantidade informada (nota1 até notaN)
                    notas = new ArrayList<>(quantidadeNotas);
                    for (int i = 1; i <= quantidadeNotas; i++) {
                        notas.add("nota" + i);
                        mensagem = "Processando a nota " + i + " de " + quantidadeNotas;
                        atualizarProgresso(i);
                    }
                    criarMensagem(FacesMessage.SEVERITY_INFO,
                            "Todas as " + quantidadeNotas + " notas foram processadas.");
                }
                case ACAO_CANCELAR -> {
                    // Percorre as notas simulando cancelamento e limpa a lista ao final
                    for (int i = 1; i <= quantidadeNotas; i++) {
                        mensagem = "Cancelando a nota " + i + " de " + quantidadeNotas;
                        atualizarProgresso(i);
                    }
                    notas = new ArrayList<>();
                    criarMensagem(FacesMessage.SEVERITY_INFO,
                            "Todas as " + quantidadeNotas + " notas foram canceladas.");
                }
                case ACAO_PROCESSAR_COM_ERRO -> {
                    // Simula uma falha proposital na metade do lote e descarta as notas parciais
                    notas = new ArrayList<>(quantidadeNotas);
                    int pontoDeErro = Math.max(1, quantidadeNotas / 2);
                    for (int i = 1; i <= quantidadeNotas; i++) {
                        notas.add("nota" + i);
                        mensagem = "Processando a nota " + i + " de " + quantidadeNotas;
                        if (i == pontoDeErro) {
                            notas = new ArrayList<>();
                            throw new IllegalStateException("Erro ao processar notas na nota " + i + ".");
                        }
                        atualizarProgresso(i);
                    }
                }
                default -> {
                    LOGGER.log(Level.WARNING, "Ação desconhecida recebida em processarNotas: {0}", acao);
                    criarMensagem(FacesMessage.SEVERITY_WARN, "Ação inválida solicitada: " + acao);
                }
            }
        } catch (InterruptedException ex) {
            // Restaura o sinalizador de interrupção da thread conforme boas práticas Java
            Thread.currentThread().interrupt();
            LOGGER.log(Level.WARNING, "Processamento de notas interrompido.", ex);
            criarMensagem(FacesMessage.SEVERITY_ERROR, "O processamento de notas foi interrompido.");
        } catch (IllegalStateException ex) {
            LOGGER.log(Level.WARNING, "Falha controlada durante o processamento de notas.", ex);
            criarMensagem(FacesMessage.SEVERITY_ERROR, "Erro: " + ex.getMessage());
        } finally {
            resetarProgresso();
        }
    }

    /**
     * Retorna o percentual atual de progresso (entre 0 e 100), garantindo valor não nulo.
     *
     * @return percentual de progresso
     */
    public Integer getProgresso() {
        if (progresso == null) {
            progresso = 0;
        }
        return progresso;
    }

    /**
     * Define o percentual atual de progresso.
     *
     * @param progresso percentual entre 0 e 100
     */
    public void setProgresso(Integer progresso) {
        this.progresso = progresso;
    }

    /**
     * Retorna a mensagem de status atual exibida no diálogo de progresso, garantindo valor não nulo.
     *
     * @return mensagem de status
     */
    public String getMensagem() {
        if (mensagem == null) {
            mensagem = "";
        }
        return mensagem;
    }

    /**
     * Define a mensagem de status atual.
     *
     * @param mensagem texto de status
     */
    public void setMensagem(String mensagem) {
        this.mensagem = mensagem;
    }

    /**
     * Retorna a quantidade de notas configurada pelo usuário.
     *
     * @return quantidade de notas
     */
    public Integer getQuantidadeNotas() {
        return quantidadeNotas;
    }

    /**
     * Define a quantidade de notas a processar ou cancelar.
     *
     * @param quantidadeNotas quantidade desejada
     */
    public void setQuantidadeNotas(Integer quantidadeNotas) {
        this.quantidadeNotas = quantidadeNotas;
    }

    /**
     * Retorna a lista de notas processadas, garantindo lista não nula.
     *
     * @return lista de notas
     */
    public List<String> getNotas() {
        if (notas == null) {
            notas = new ArrayList<>();
        }
        return notas;
    }

    /**
     * Define a lista de notas processadas.
     *
     * @param notas lista de notas
     */
    public void setNotas(List<String> notas) {
        this.notas = notas;
    }

    /**
     * Retorna o intervalo de atualização (em milissegundos) usado entre cada nota.
     *
     * @return intervalo em milissegundos
     */
    public long getIntervaloAtualizacaoMs() {
        return intervaloAtualizacaoMs;
    }

    /**
     * Permite ajustar o intervalo de atualização (útil em testes unitários).
     *
     * @param intervaloAtualizacaoMs intervalo em milissegundos (valores negativos são ignorados)
     */
    public void setIntervaloAtualizacaoMs(long intervaloAtualizacaoMs) {
        if (intervaloAtualizacaoMs >= 0) {
            this.intervaloAtualizacaoMs = intervaloAtualizacaoMs;
        }
    }
}
