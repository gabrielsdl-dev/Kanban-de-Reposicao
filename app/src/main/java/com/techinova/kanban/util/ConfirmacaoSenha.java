package com.techinova.kanban.util;

import android.content.Context;
import android.view.LayoutInflater;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.MutableLiveData;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.techinova.kanban.R;
import com.techinova.kanban.data.AuthRepository;
import com.techinova.kanban.data.RepositorioCallback;
import com.techinova.kanban.databinding.DialogoConfirmarSenhaBinding;

/**
 * Proteção contra exclusão por engano: pede a senha de QUEM ESTÁ LOGADO e confirma no
 * Firebase Auth (reautenticação) antes de executar a ação.
 *
 * - Na tela (Activity): ConfirmacaoSenha.pedir(...) mostra o diálogo e devolve a senha digitada.
 * - No ViewModel: ConfirmacaoSenha.executar(...) confere a senha e só então roda a ação.
 *
 * Nenhuma senha fica guardada no app.
 */
public final class ConfirmacaoSenha {

    private ConfirmacaoSenha() {
    }

    public interface OnSenhaDigitada {
        void onSenha(String senha);
    }

    /**
     * Mostra o diálogo com o campo de senha.
     *
     * @param mensagem texto já pronto (pode ter o nome do posto/colaborador).
     * @param botao    texto do botão de confirmar (ex.: "Excluir").
     */
    public static void pedir(@NonNull Context context, @StringRes int titulo, @NonNull String mensagem,
                             @StringRes int botao, @NonNull OnSenhaDigitada callback) {
        DialogoConfirmarSenhaBinding b = DialogoConfirmarSenhaBinding.inflate(LayoutInflater.from(context));

        AlertDialog dialogo = new MaterialAlertDialogBuilder(context)
                .setTitle(titulo)
                .setMessage(mensagem)
                .setView(b.getRoot())
                .setNegativeButton(R.string.cancelar, null)
                .setPositiveButton(botao, null) // o clique é tratado abaixo para não fechar com senha vazia
                .create();

        dialogo.setOnShowListener(d -> dialogo.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String senha = b.edtSenhaConfirmacao.getText() != null
                    ? b.edtSenhaConfirmacao.getText().toString()
                    : "";
            if (senha.isEmpty()) {
                b.tilSenhaConfirmacao.setError(context.getString(R.string.erro_senha_vazia));
                return;
            }
            dialogo.dismiss();
            callback.onSenha(senha);
        }));
        dialogo.show();
    }

    /**
     * Confere a senha e, se estiver certa, executa a ação.
     * Senha errada vira R.string.erro_senha_incorreta em mensagemErro.
     * A ação é responsável por desligar o "carregando" quando terminar.
     */
    public static void executar(AuthRepository auth, String senha,
                                MutableLiveData<Boolean> carregando,
                                MutableLiveData<Integer> mensagemErro,
                                Runnable acao) {
        carregando.setValue(true);
        auth.confirmarSenha(senha, new RepositorioCallback<Void>() {
            @Override
            public void onSucesso(Void resultado) {
                acao.run();
            }

            @Override
            public void onErro(Exception e) {
                carregando.setValue(false);
                mensagemErro.setValue(e instanceof FirebaseAuthInvalidCredentialsException
                        ? R.string.erro_senha_incorreta
                        : ErrosFirebase.traduzir(e));
            }
        });
    }
}
