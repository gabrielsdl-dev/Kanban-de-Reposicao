package com.techinova.kanban.ui.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.techinova.kanban.R;
import com.techinova.kanban.databinding.ActivityOperadoresBinding;
import com.techinova.kanban.model.Posto;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.ConfirmacaoSenha;
import com.techinova.kanban.util.InsetsUtil;
import com.techinova.kanban.util.NomeUsuario;

import java.util.List;

/**
 * Lista de todos os operadores cadastrados (logística), no mesmo padrão da lista de postos.
 * - Busca por nome/e-mail e filtro "Sem posto".
 * - Tocar no operador abre o detalhe: trocar o posto ou excluir (com senha).
 */
public class OperadoresActivity extends AppCompatActivity {

    private ActivityOperadoresBinding binding;
    private OperadoresViewModel viewModel;
    private OperadoresAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        InsetsUtil.ativarEdgeToEdge(this);
        binding = ActivityOperadoresBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtil.aplicar(binding.getRoot(), binding.appBar);
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        viewModel = new ViewModelProvider(this).get(OperadoresViewModel.class);

        adapter = new OperadoresAdapter(viewModel::nomePosto, this::mostrarDetalhe);
        binding.rvOperadores.setAdapter(adapter);
        binding.estadoVazio.imgEstadoVazio.setImageResource(R.drawable.ic_pessoa);

        configurarFiltros();
        observarViewModel();
    }

    private void configurarFiltros() {
        binding.edtBusca.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                viewModel.setBusca(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.grupoFiltro.setOnCheckedStateChangeListener((grupo, ids) ->
                viewModel.setSomenteSemPosto(ids.contains(R.id.chipSemPosto)));
    }

    private void observarViewModel() {
        viewModel.getFiltrados().observe(this, lista -> {
            adapter.submeterLista(lista);
            boolean vazio = lista == null || lista.isEmpty();
            binding.estadoVazio.getRoot().setVisibility(vazio ? View.VISIBLE : View.GONE);
            binding.rvOperadores.setVisibility(vazio ? View.GONE : View.VISIBLE);
            if (vazio) {
                // Sem nenhum operador x busca/filtro sem resultado
                boolean temOperadores = viewModel.temOperadores();
                binding.estadoVazio.txtEstadoVazio.setText(temOperadores
                        ? R.string.operadores_nada_encontrado : R.string.operadores_vazio);
                binding.estadoVazio.txtEstadoVazioDica.setText(temOperadores
                        ? R.string.operadores_nada_encontrado_dica : R.string.operadores_vazio_dica);
            }
        });

        viewModel.getCarregando().observe(this, c ->
                binding.progresso.setVisibility(Boolean.TRUE.equals(c) ? View.VISIBLE : View.GONE));

        viewModel.getMensagemSucesso().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_SHORT).show();
            viewModel.limparMensagens();
        });

        viewModel.getMensagemErro().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_LONG).show();
            viewModel.limparMensagens();
        });
    }

    /** Detalhe do operador: e-mail e posto, com as ações Trocar posto e Excluir. */
    private void mostrarDetalhe(Usuario operador) {
        String nome = NomeUsuario.exibir(this, operador);
        String posto = viewModel.nomePosto(operador);
        String email = operador.getEmail() != null ? operador.getEmail() : "—";
        String mensagem = getString(R.string.detalhe_operador_mensagem, email,
                posto != null ? posto : getString(R.string.operador_sem_posto));

        new MaterialAlertDialogBuilder(this)
                .setTitle(nome)
                .setIcon(R.drawable.ic_pessoa)
                .setMessage(mensagem)
                .setPositiveButton(R.string.btn_trocar_posto, (d, w) -> escolherPosto(operador))
                .setNeutralButton(R.string.btn_excluir, (d, w) ->
                        ConfirmacaoSenha.pedir(this, R.string.dialogo_excluir_operador_titulo,
                                getString(R.string.dialogo_excluir_operador_mensagem, nome),
                                R.string.btn_excluir,
                                senha -> viewModel.excluir(operador, senha)))
                .setNegativeButton(R.string.fechar, null)
                .show();
    }

    /** Lista de postos para trocar (primeira opção = deixar sem posto). O posto atual vem marcado. */
    private void escolherPosto(Usuario operador) {
        List<Posto> postos = viewModel.getPostos().getValue();
        int qtd = postos == null ? 0 : postos.size();

        String[] opcoes = new String[qtd + 1];
        opcoes[0] = getString(R.string.opcao_sem_posto);
        int marcado = 0;
        for (int i = 0; i < qtd; i++) {
            opcoes[i + 1] = postos.get(i).getNome();
            if (postos.get(i).getId() != null && postos.get(i).getId().equals(operador.getPostoId())) {
                marcado = i + 1;
            }
        }
        final int atual = marcado;

        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.dialogo_trocar_posto_titulo, NomeUsuario.exibir(this, operador)))
                .setSingleChoiceItems(opcoes, atual, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == atual) return; // nada mudou
                    String postoId = which == 0 ? null : postos.get(which - 1).getId();
                    viewModel.trocarPosto(operador, postoId);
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
