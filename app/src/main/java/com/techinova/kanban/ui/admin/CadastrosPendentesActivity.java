package com.techinova.kanban.ui.admin;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.techinova.kanban.R;
import com.techinova.kanban.databinding.ActivityCadastrosPendentesBinding;
import com.techinova.kanban.model.Posto;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.ConfirmacaoSenha;
import com.techinova.kanban.util.Constantes;
import com.techinova.kanban.util.InsetsUtil;
import com.techinova.kanban.util.NomeUsuario;

import java.util.List;

/**
 * Lista quem se cadastrou e ainda não tem perfil, com o perfil que a pessoa pediu.
 * A logística libera como OPERADOR (e já pode escolher o posto), libera como LOGÍSTICA
 * (com senha) ou recusa o cadastro (com senha).
 */
public class CadastrosPendentesActivity extends AppCompatActivity {

    private ActivityCadastrosPendentesBinding binding;
    private CadastrosPendentesViewModel viewModel;
    private CadastrosPendentesAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        InsetsUtil.ativarEdgeToEdge(this);
        binding = ActivityCadastrosPendentesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtil.aplicar(binding.getRoot(), binding.appBar);
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        viewModel = new ViewModelProvider(this).get(CadastrosPendentesViewModel.class);

        adapter = new CadastrosPendentesAdapter(this::escolherAcao);
        binding.rvPendentes.setAdapter(adapter);
        binding.estadoVazio.txtEstadoVazio.setText(R.string.pendentes_vazio);
        binding.estadoVazio.txtEstadoVazioDica.setText(R.string.pendentes_vazio_dica);
        binding.estadoVazio.imgEstadoVazio.setImageResource(R.drawable.ic_pessoa_adicionar);

        observarViewModel();
    }

    private void observarViewModel() {
        viewModel.getPendentes().observe(this, lista -> {
            adapter.submeterLista(lista);
            boolean vazio = lista == null || lista.isEmpty();
            binding.estadoVazio.getRoot().setVisibility(vazio ? View.VISIBLE : View.GONE);
            binding.rvPendentes.setVisibility(vazio ? View.GONE : View.VISIBLE);
        });

        viewModel.getCarregando().observe(this, c ->
                binding.progresso.setVisibility(Boolean.TRUE.equals(c) ? View.VISIBLE : View.GONE));

        viewModel.getMensagemSucesso().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_LONG).show();
            viewModel.limparMensagens();
        });

        viewModel.getMensagemErro().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_LONG).show();
            viewModel.limparMensagens();
        });
    }

    /**
     * Diálogo: liberar como operador, liberar como logística ou recusar.
     * O perfil que a pessoa pediu no cadastro aparece marcado com "(pedido)".
     * Logística e recusa pedem a senha de quem está logado.
     */
    private void escolherAcao(Usuario usuario) {
        String pedido = " " + getString(R.string.sufixo_perfil_pedido);
        boolean pediuOperador = Constantes.PERFIL_OPERADOR.equals(usuario.getPerfilSolicitado());
        String[] opcoes = {
                getString(R.string.opcao_liberar_operador) + (pediuOperador ? pedido : ""),
                getString(R.string.opcao_liberar_logistica) + (usuario.isSolicitouLogistica() ? pedido : ""),
                getString(R.string.opcao_recusar_cadastro)
        };
        String nome = NomeUsuario.exibir(this, usuario);

        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dialogo_acao_pendente_titulo, nome))
                .setItems(opcoes, (dialog, which) -> {
                    if (which == 0) {
                        escolherPosto(usuario);
                    } else if (which == 1) {
                        ConfirmacaoSenha.pedir(this, R.string.dialogo_liberar_logistica_titulo,
                                getString(R.string.dialogo_liberar_logistica_mensagem, nome),
                                R.string.btn_liberar,
                                senha -> viewModel.liberarLogistica(usuario, senha));
                    } else {
                        ConfirmacaoSenha.pedir(this, R.string.dialogo_recusar_titulo,
                                getString(R.string.dialogo_recusar_mensagem, nome),
                                R.string.btn_recusar,
                                senha -> viewModel.recusar(usuario, senha));
                    }
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    /** Diálogo: escolher o posto do novo operador (primeira opção = escolher depois). */
    private void escolherPosto(Usuario usuario) {
        List<Posto> postos = viewModel.getPostos().getValue();
        int qtd = postos == null ? 0 : postos.size();

        String[] opcoes = new String[qtd + 1];
        opcoes[0] = getString(R.string.opcao_posto_depois);
        for (int i = 0; i < qtd; i++) {
            opcoes[i + 1] = postos.get(i).getNome();
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dialogo_liberar_titulo, NomeUsuario.exibir(this, usuario)))
                .setItems(opcoes, (dialog, which) -> {
                    String postoId = which == 0 ? null : postos.get(which - 1).getId();
                    viewModel.liberarOperador(usuario, postoId);
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        viewModel.ouvir();
    }

    @Override
    protected void onStop() {
        super.onStop();
        viewModel.parar();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
