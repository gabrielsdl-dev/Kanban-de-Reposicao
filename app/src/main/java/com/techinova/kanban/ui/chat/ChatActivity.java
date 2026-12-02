package com.techinova.kanban.ui.chat;

import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.techinova.kanban.data.CartaoRepository;
import com.techinova.kanban.data.RepositorioCallback;
import com.techinova.kanban.databinding.ActivityChatBinding;
import com.techinova.kanban.model.Cartao;
import com.techinova.kanban.model.Insumo;
import com.techinova.kanban.model.MensagemChat;
import com.techinova.kanban.model.Posto;
import com.techinova.kanban.model.Status;
import com.techinova.kanban.ui.operador.OperadorViewModel;
import com.techinova.kanban.util.InsetsUtil;
import com.techinova.kanban.util.TempoUtil;
import com.techinova.kanban.util.Constantes;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class ChatActivity extends AppCompatActivity {

    private static final String MODELO_GEMINI = "gemini-3.1-flash-lite"; // use o que funcionou
    private static final int MAX_HISTORICO_NO_PROMPT = 8;

    private ActivityChatBinding binding;
    private ChatAdapter adapter;
    private GenerativeModelFutures modelo;
    private OperadorViewModel viewModel;
    private boolean aguardandoPedido = false;

    /** Pedidos já concluídos do posto (coleção historico), usados só como contexto do bot. */
    private List<Cartao> historicoPedidos = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        InsetsUtil.ativarEdgeToEdge(this);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtil.aplicar(binding.getRoot(), binding.appBar);
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        ChatHistorico.prepararPara(usuario != null ? usuario.getUid() : null);

        viewModel = new ViewModelProvider(this).get(OperadorViewModel.class);

        adapter = new ChatAdapter();
        adapter.definirLista(ChatHistorico.getMensagens());
        binding.rvMensagens.setAdapter(adapter);
        rolarParaFim();

        if (ChatHistorico.getMensagens().isEmpty()) {
            adicionar(new MensagemChat("Oi! Sou o assistente do app. Posso consultar seus "
                    + "pedidos ou abrir um pedido de insumo pra você.", false));
        }

        GenerativeModel gm = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel(MODELO_GEMINI);
        modelo = GenerativeModelFutures.from(gm);

        viewModel.carregarUsuarioEPosto();
        observarViewModel();

        binding.btnEnviar.setOnClickListener(v -> enviar());
    }

    private void observarViewModel() {
        viewModel.getPosto().observe(this, posto -> {
            if (posto == null) return;
            viewModel.ouvirCartoes(posto.getId());
            carregarHistorico(posto.getId());
        });

        viewModel.getPedidoAberto().observe(this, aberto -> {
            if (Boolean.TRUE.equals(aberto) && aguardandoPedido) {
                aguardandoPedido = false;
                adicionar(new MensagemChat("Pedido aberto! Você acompanha em \"Meus pedidos\".", false));
            }
        });

        viewModel.getMensagemErro().observe(this, erroRes -> {
            if (erroRes != null && aguardandoPedido) {
                aguardandoPedido = false;
                adicionar(new MensagemChat(getString(erroRes), false));
                viewModel.limparMensagens();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        Posto posto = viewModel.getPosto().getValue();
        if (posto != null) {
            viewModel.ouvirCartoes(posto.getId());
            carregarHistorico(posto.getId()); // atualiza se algo foi confirmado enquanto o chat estava fechado
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        viewModel.pararDeOuvirCartoes();
    }

    /** Busca os pedidos já concluídos do posto. Se falhar, o chat segue normal, sem histórico. */
    private void carregarHistorico(String postoId) {
        new CartaoRepository().buscarHistoricoDoPosto(postoId,
                new RepositorioCallback<List<Cartao>>() {
                    @Override
                    public void onSucesso(List<Cartao> lista) {
                        historicoPedidos = lista != null ? lista : new ArrayList<>();
                    }

                    @Override
                    public void onErro(Exception e) {
                        Log.w("Chat", "Sem histórico de pedidos: " + e.getMessage());
                    }
                });
    }

    private void enviar() {
        String texto = binding.edtMensagem.getText().toString().trim();
        if (texto.isEmpty()) return;

        Posto posto = viewModel.getPosto().getValue();
        List<Cartao> cartoes = viewModel.getCartoes().getValue();
        if (posto == null || cartoes == null) {
            Snackbar.make(binding.getRoot(),
                    "Carregando os dados do seu posto, tente de novo em instantes.",
                    Snackbar.LENGTH_SHORT).show();
            return;
        }

        // monta o prompt ANTES de adicionar a nova mensagem ao histórico
        String prompt = montarPrompt(posto, texto);

        binding.edtMensagem.setText("");
        adicionar(new MensagemChat(texto, true));
        binding.btnEnviar.setEnabled(false);

        Content conteudo = new Content.Builder().addText(prompt).build();
        ListenableFuture<GenerateContentResponse> futuro = modelo.generateContent(conteudo);

        Futures.addCallback(futuro, new FutureCallback<GenerateContentResponse>() {
            @Override
            public void onSuccess(GenerateContentResponse resposta) {
                if (isFinishing() || isDestroyed()) return;
                binding.btnEnviar.setEnabled(true);
                try {
                    processarResposta(posto, resposta.getText());
                } catch (Exception e) {
                    adicionar(new MensagemChat("Não consegui processar a resposta agora. Tente novamente.", false));
                }
            }

            @Override
            public void onFailure(Throwable erro) {
                if (isFinishing() || isDestroyed()) return;
                binding.btnEnviar.setEnabled(true);
                Snackbar.make(binding.getRoot(), "Erro: " + erro.getMessage(),
                        Snackbar.LENGTH_LONG).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    // ---------- Contexto enviado ao Gemini (Etapa 3) ----------

    private String montarPrompt(Posto posto, String pergunta) {
        StringBuilder sb = new StringBuilder();
        sb.append("Você é o assistente do app Kanban de Reposição de insumos industriais. ")
                .append("Responda em português, de forma curta e simpática. ")
                .append("Use SOMENTE os dados abaixo; se a informação não estiver neles, diga que não sabe.\n\n");

        sb.append("Posto do operador: ").append(posto.getNome()).append("\n");
        sb.append("Insumos que podem ser pedidos (use o nome exato): ");
        List<Insumo> insumos = posto.getInsumos();
        if (insumos != null) {
            for (int i = 0; i < insumos.size(); i++) {
                if (i > 0) sb.append("; ");
                sb.append(insumos.get(i).getNome());
            }
        }
        sb.append("\nUrgência: 1 = normal, 2 = alta, 3 = crítica.\n\n");

        sb.append("Pedidos do posto agora:\n");
        List<Cartao> cartoes = viewModel.getCartoes().getValue();
        if (cartoes == null || cartoes.isEmpty()) {
            sb.append("(nenhum pedido em andamento)\n");
        } else {
            for (Cartao c : cartoes) {
                sb.append("- ").append(c.getInsumoNome())
                        .append(" | status: ").append(getString(Status.rotulo(c.getStatus())))
                        .append(" | urgência ").append(c.getUrgencia())
                        .append(" | aberto ").append(TempoUtil.formatarDecorrido(this, c.getAbertoEm()))
                        .append("\n");
            }
        }

        sb.append("\nPedidos já concluídos, do mais recente ao mais antigo ")
                .append("(use para responder sobre pedidos antigos; eles NÃO bloqueiam novos pedidos):\n");
        if (historicoPedidos.isEmpty()) {
            sb.append("(nenhum)\n");
        } else {
            for (Cartao c : historicoPedidos) {
                sb.append("- ").append(c.getInsumoNome())
                        .append(" | urgência ").append(c.getUrgencia())
                        .append(" | aberto ").append(TempoUtil.formatarDecorrido(this, c.getAbertoEm()))
                        .append("\n");
            }
        }

        sb.append("\nFORMATO DA RESPOSTA: responda SEMPRE e SOMENTE com um JSON válido, ")
                .append("sem markdown e sem texto fora do JSON.\n")
                .append("- Se o operador quiser abrir/pedir um insumo: ")
                .append("{\"acao\":\"abrir\",\"insumo\":\"<nome exato da lista>\",\"urgencia\":1,\"quantidade\":1,\"texto\":\"<frase curta>\"} ")
                .append("(se ele não disser a urgência, use 1; se não disser a quantidade, use 1).\n")
                .append("- Para qualquer outra coisa: {\"acao\":\"responder\",\"texto\":\"<resposta>\"}.\n")
                .append("- Nunca diga que abriu um pedido: quem abre é o app, depois da confirmação do operador.\n")
                .append("- A lista \"Pedidos do posto agora\" é a única fonte da verdade. ")
                .append("Ignore recusas ou avisos de pedido duplicado que aparecem na conversa recente: ")
                .append("se o insumo NÃO está nessa lista, ele está livre e você deve responder com acao \"abrir\".\n\n");

        sb.append("Conversa recente:\n");
        List<MensagemChat> hist = ChatHistorico.getMensagens();
        int inicio = Math.max(0, hist.size() - MAX_HISTORICO_NO_PROMPT);
        for (int i = inicio; i < hist.size(); i++) {
            MensagemChat m = hist.get(i);
            if (!m.isDoUsuario() && (m.getTexto().startsWith("Já existe um pedido")
                    || m.getTexto().startsWith("Você já tem um pedido")
                    || m.getTexto().startsWith("Tudo bem, não abri"))) {
                continue;
            }
            sb.append(m.isDoUsuario() ? "Operador: " : "Assistente: ").append(m.getTexto()).append("\n");
        }
        sb.append("Operador: ").append(pergunta).append("\nAssistente:");
        return sb.toString();
    }

    // ---------- Ler a resposta e abrir pedido com confirmação (Etapa 4) ----------

    private void processarResposta(Posto posto, String bruto) {
        if (bruto == null) {
            adicionar(new MensagemChat("(sem resposta)", false));
            return;
        }
        try {
            JSONObject obj = new JSONObject(extrairJson(bruto));
            String texto = obj.optString("texto", "");

            if ("abrir".equals(obj.optString("acao"))) {
                if (!texto.isEmpty()) adicionar(new MensagemChat(texto, false));
                confirmarPedido(posto, obj.optString("insumo"), obj.optInt("urgencia", 1),
                        obj.optInt("quantidade", 1));
            } else {
                adicionar(new MensagemChat(texto.isEmpty() ? bruto : texto, false));
            }
        } catch (JSONException e) {
            adicionar(new MensagemChat(bruto, false)); // não veio JSON: mostra o texto mesmo
        }
    }

    /** Tira cercas de markdown e pega só do primeiro { ao último }. */
    private String extrairJson(String texto) {
        int ini = texto.indexOf('{');
        int fim = texto.lastIndexOf('}');
        return (ini >= 0 && fim > ini) ? texto.substring(ini, fim + 1) : texto;
    }

    private void confirmarPedido(Posto posto, String nomeInsumo, int urgencia, int quantidade) {
        // valida: nunca confia direto no que o modelo devolveu
        List<Insumo> insumos = posto.getInsumos();
        int indice = -1;
        if (insumos != null) {
            for (int i = 0; i < insumos.size(); i++) {
                if (insumos.get(i).getNome().equalsIgnoreCase(nomeInsumo.trim())) {
                    indice = i;
                    break;
                }
            }
        }
        if (indice < 0) {
            adicionar(new MensagemChat("Não encontrei esse insumo no seu posto. "
                    + "Pode me dizer o nome de novo?", false));
            return;
        }
        if (urgencia < Status.Urgencia.NORMAL || urgencia > Status.Urgencia.CRITICA) {
            urgencia = Status.Urgencia.NORMAL;
        }
        if (quantidade < 1) quantidade = 1;
        if (quantidade > Constantes.QUANTIDADE_MAXIMA) quantidade = Constantes.QUANTIDADE_MAXIMA;

        final int idx = indice;
        final int urg = urgencia;
        final int qtd = quantidade;
        String nomeCerto = insumos.get(idx).getNome();

        new MaterialAlertDialogBuilder(this)
                .setTitle("Abrir pedido?")
                .setMessage(nomeCerto + "\nQuantidade: " + qtd + "\nUrgência: "
                        + getString(Status.Urgencia.rotulo(urg)).toLowerCase())
                .setCancelable(false)
                .setNegativeButton("Cancelar", (d, w) ->
                        adicionar(new MensagemChat("Tudo bem, não abri o pedido.", false)))
                .setPositiveButton("Confirmar", (d, w) -> {
                    viewModel.limparMensagens();
                    aguardandoPedido = true;
                    viewModel.selecionarInsumo(idx);
                    viewModel.selecionarUrgencia(urg);
                    viewModel.abrirPedido(qtd);
                })
                .show();
    }

    // ---------- Lista ----------

    private void adicionar(MensagemChat mensagem) {
        ChatHistorico.adicionar(mensagem);
        adapter.adicionar(mensagem);
        rolarParaFim();
    }

    private void rolarParaFim() {
        if (adapter.getItemCount() > 0) {
            binding.rvMensagens.scrollToPosition(adapter.ultimaPosicao());
        }
    }

    // Seta de voltar da toolbar: volta para a tela que abriu o chat.
    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}