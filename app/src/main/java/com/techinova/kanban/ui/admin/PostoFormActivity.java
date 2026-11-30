package com.techinova.kanban.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.techinova.kanban.R;
import com.techinova.kanban.databinding.ActivityPostoFormBinding;
import com.techinova.kanban.model.Insumo;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.NomeUsuario;
import com.techinova.kanban.ui.auth.LoginActivity;
import com.techinova.kanban.util.ConfirmacaoSenha;
import com.techinova.kanban.util.Constantes;
import com.techinova.kanban.util.InsetsUtil;
import com.techinova.kanban.util.Validacao;

import java.util.List;

/**
 * C1 / NC6 / NC7: cadastro/edição de posto com seus insumos.
 * - Sem extra            -> novo posto
 * - EXTRA_POSTO_ID       -> edição (carrega o posto)
 * NC7: o texto dos campos sobrevive sozinho (têm id); a lista de insumos fica no PostoViewModel.
 * Responsável: Pessoa A.
 */
public class PostoFormActivity extends AppCompatActivity {

    private ActivityPostoFormBinding binding;
    private PostoViewModel viewModel;
    private InsumosEditAdapter adapter;
    private OperadoresPostoViewModel operadoresViewModel;
    private OperadoresVinculadosAdapter operadoresAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        InsetsUtil.ativarEdgeToEdge(this);
        binding = ActivityPostoFormBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtil.aplicar(binding.getRoot(), binding.appBar);
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        viewModel = new ViewModelProvider(this).get(PostoViewModel.class);

        adapter = new InsumosEditAdapter((posicao, insumo) -> viewModel.removerInsumo(posicao));
        binding.rvInsumos.setAdapter(adapter);

        operadoresViewModel = new ViewModelProvider(this).get(OperadoresPostoViewModel.class);
        operadoresAdapter = new OperadoresVinculadosAdapter(this::confirmarDesvincular);
        binding.rvOperadores.setAdapter(operadoresAdapter);

        String postoId = getIntent().getStringExtra(Constantes.EXTRA_POSTO_ID);
        if (postoId != null) {
            binding.toolbar.setTitle(R.string.posto_form_titulo_editar);
            viewModel.carregarPosto(postoId);
            operadoresViewModel.setPostoId(postoId);
        }
        // Vincular operadores só depois que o posto existe (tem id).
        binding.grupoOperadores.setVisibility(postoId != null ? View.VISIBLE : View.GONE);
        binding.txtOperadoresSalvarAntes.setVisibility(postoId != null ? View.GONE : View.VISIBLE);

        configurarCliques();
        observarViewModel();
        observarOperadores();
    }

    @Override
    protected void onStart() {
        super.onStart();
        operadoresViewModel.ouvir();
    }

    @Override
    protected void onStop() {
        super.onStop();
        operadoresViewModel.parar();
    }

    // ================= Operadores do posto =================

    private void observarOperadores() {
        operadoresViewModel.getVinculados().observe(this, lista -> {
            operadoresAdapter.submeterLista(lista);
            binding.txtSemOperadores.setVisibility(lista == null || lista.isEmpty() ? View.VISIBLE : View.GONE);
        });

        operadoresViewModel.getCarregando().observe(this, c ->
                binding.btnVincularOperador.setEnabled(!Boolean.TRUE.equals(c)));

        operadoresViewModel.getMensagemSucesso().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_SHORT).show();
            operadoresViewModel.limparMensagens();
        });

        operadoresViewModel.getMensagemErro().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_LONG).show();
            operadoresViewModel.limparMensagens();
        });

        binding.btnVincularOperador.setOnClickListener(v -> escolherOperador());
    }

    /** Lista os operadores que não estão neste posto; quem já está em outro posto é "movido". */
    private void escolherOperador() {
        List<Usuario> disponiveis = operadoresViewModel.operadoresDisponiveis();
        if (disponiveis.isEmpty()) {
            Snackbar.make(binding.getRoot(), R.string.msg_nenhum_operador_disponivel, Snackbar.LENGTH_LONG).show();
            return;
        }

        String[] rotulos = new String[disponiveis.size()];
        for (int i = 0; i < disponiveis.size(); i++) {
            Usuario u = disponiveis.get(i);
            String postoAtual = operadoresViewModel.nomePostoAtual(u);
            String situacao = postoAtual == null
                    ? getString(R.string.operador_sem_posto_rotulo)
                    : getString(R.string.operador_em_posto_rotulo, postoAtual);
            rotulos[i] = NomeUsuario.exibir(this, u) + " — " + situacao;
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialogo_vincular_titulo)
                .setItems(rotulos, (dialog, which) -> {
                    Usuario escolhido = disponiveis.get(which);
                    String postoAtual = operadoresViewModel.nomePostoAtual(escolhido);
                    if (postoAtual == null) {
                        operadoresViewModel.vincular(escolhido);
                    } else {
                        new MaterialAlertDialogBuilder(this)
                                .setTitle(R.string.dialogo_mover_titulo)
                                .setMessage(getString(R.string.dialogo_mover_mensagem,
                                        NomeUsuario.exibir(this, escolhido), postoAtual))
                                .setNegativeButton(R.string.cancelar, null)
                                .setPositiveButton(R.string.btn_mover,
                                        (d, w) -> operadoresViewModel.vincular(escolhido))
                                .show();
                    }
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void confirmarDesvincular(Usuario operador) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialogo_desvincular_titulo)
                .setMessage(getString(R.string.dialogo_desvincular_mensagem, NomeUsuario.exibir(this, operador)))
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(R.string.btn_desvincular, (d, w) -> operadoresViewModel.desvincular(operador))
                .show();
    }

    private void configurarCliques() {
        binding.btnAdicionarInsumo.setOnClickListener(v -> {
            int erro = viewModel.adicionarInsumo(Validacao.texto(binding.tilNomeInsumo));
            if (erro != 0) {
                binding.tilNomeInsumo.setError(getString(erro));
                return;
            }
            binding.tilNomeInsumo.setError(null);
            binding.edtNomeInsumo.setText("");
            binding.txtErroInsumos.setVisibility(View.GONE);
        });

        binding.btnSalvar.setOnClickListener(v -> {
            boolean ok = Validacao.obrigatorio(binding.tilNomePosto, R.string.erro_nome_posto);

            List<Insumo> insumos = viewModel.getInsumosFormulario().getValue();
            if (insumos == null || insumos.isEmpty()) {
                binding.txtErroInsumos.setVisibility(View.VISIBLE);
                ok = false;
            } else {
                binding.txtErroInsumos.setVisibility(View.GONE);
            }

            if (!ok) return;

            viewModel.salvar(Validacao.texto(binding.tilNomePosto));
        });
    }

    private void observarViewModel() {
        viewModel.getInsumosFormulario().observe(this, lista -> {
            adapter.submeterLista(lista);
            binding.txtSemInsumos.setVisibility(lista == null || lista.isEmpty() ? View.VISIBLE : View.GONE);
        });

        viewModel.getNomeCarregado().observe(this, nome -> {
            if (nome != null && Validacao.texto(binding.tilNomePosto).isEmpty()) {
                binding.edtNomePosto.setText(nome);
            }
        });

        viewModel.getCarregando().observe(this, c -> {
            boolean carregando = Boolean.TRUE.equals(c);
            binding.progresso.setVisibility(carregando ? View.VISIBLE : View.GONE);
            binding.btnSalvar.setEnabled(!carregando);
        });

        viewModel.getSalvo().observe(this, salvo -> {
            if (!Boolean.TRUE.equals(salvo)) return;
            Toast.makeText(this, R.string.msg_posto_salvo, Toast.LENGTH_SHORT).show();
            finish();
        });

        viewModel.getExcluido().observe(this, excluido -> {
            if (!Boolean.TRUE.equals(excluido)) return;
            Toast.makeText(this, R.string.msg_posto_excluido, Toast.LENGTH_SHORT).show();
            finish();
        });

        viewModel.getMensagemErro().observe(this, res -> {
            if (res == null) return;
            Snackbar.make(binding.getRoot(), res, Snackbar.LENGTH_LONG).show();
            viewModel.limparMensagem();
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Em edição aparece "Excluir posto"; em posto novo, só "Sair".
        getMenuInflater().inflate(viewModel.isEdicao() ? R.menu.menu_posto_form : R.menu.menu_principal, menu);
        return true;
    }

    /** Pede a senha de quem está logado antes de excluir o posto. */
    private void confirmarExclusao() {
        String nome = Validacao.texto(binding.tilNomePosto);
        ConfirmacaoSenha.pedir(this, R.string.dialogo_excluir_posto_titulo,
                getString(R.string.dialogo_excluir_posto_mensagem,
                        nome.isEmpty() ? getString(R.string.este_posto) : nome),
                R.string.btn_excluir,
                senha -> viewModel.excluir(senha));
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        if (item.getItemId() == R.id.acaoExcluirPosto) {
            confirmarExclusao();
            return true;
        }
        if (item.getItemId() == R.id.acaoSair) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.dialogo_sair_titulo)
                    .setMessage(R.string.dialogo_sair_mensagem)
                    .setNegativeButton(R.string.cancelar, null)
                    .setPositiveButton(R.string.sim, (dialog, which) -> {
                        viewModel.sair();
                        Intent intent = new Intent(this, LoginActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    })
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}