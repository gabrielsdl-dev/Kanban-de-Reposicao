package com.techinova.kanban.ui.admin;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;
import com.techinova.kanban.R;
import com.techinova.kanban.data.AuthRepository;
import com.techinova.kanban.data.PostoRepository;
import com.techinova.kanban.data.RepositorioCallback;
import com.techinova.kanban.data.UsuarioRepository;
import com.techinova.kanban.model.Posto;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.ConfirmacaoSenha;
import com.techinova.kanban.util.ErrosFirebase;
import com.techinova.kanban.util.NomeUsuario;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Cadastros pendentes (usuários sem perfil). A logística pode liberar como operador,
 * liberar como logística (com senha) ou recusar o cadastro (com senha).
 */
public class CadastrosPendentesViewModel extends ViewModel {

    private final AuthRepository authRepositorio = new AuthRepository();
    private final UsuarioRepository usuarioRepositorio = new UsuarioRepository();
    private final PostoRepository postoRepositorio = new PostoRepository();

    private final MutableLiveData<List<Usuario>> pendentes = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Posto>> postos = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> carregando = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> mensagemErro = new MutableLiveData<>();
    private final MutableLiveData<Integer> mensagemSucesso = new MutableLiveData<>();

    private ListenerRegistration registroPendentes;
    private ListenerRegistration registroPostos;

    public LiveData<List<Usuario>> getPendentes() {
        return pendentes;
    }

    public LiveData<List<Posto>> getPostos() {
        return postos;
    }

    public LiveData<Boolean> getCarregando() {
        return carregando;
    }

    public LiveData<Integer> getMensagemErro() {
        return mensagemErro;
    }

    public LiveData<Integer> getMensagemSucesso() {
        return mensagemSucesso;
    }

    public void limparMensagens() {
        mensagemErro.setValue(null);
        mensagemSucesso.setValue(null);
    }

    /** Chamar no onStart() (NC2). */
    public void ouvir() {
        parar();
        registroPendentes = usuarioRepositorio.ouvirPendentes(new RepositorioCallback<List<Usuario>>() {
            @Override
            public void onSucesso(List<Usuario> lista) {
                List<Usuario> ordenada = new ArrayList<>(lista);
                Collections.sort(ordenada, NomeUsuario.POR_NOME);
                pendentes.setValue(ordenada);
            }

            @Override
            public void onErro(Exception e) {
                mensagemErro.setValue(ErrosFirebase.traduzir(e));
            }
        });
        registroPostos = postoRepositorio.ouvirPostos(new RepositorioCallback<List<Posto>>() {
            @Override
            public void onSucesso(List<Posto> lista) {
                postos.setValue(lista);
            }

            @Override
            public void onErro(Exception e) {
                mensagemErro.setValue(ErrosFirebase.traduzir(e));
            }
        });
    }

    /** Chamar no onStop() (NC2). */
    public void parar() {
        if (registroPendentes != null) {
            registroPendentes.remove();
            registroPendentes = null;
        }
        if (registroPostos != null) {
            registroPostos.remove();
            registroPostos = null;
        }
    }

    /** Libera como operador; postoId null = vincular depois (pelo formulário do posto). */
    public void liberarOperador(Usuario usuario, @Nullable String postoId) {
        carregando.setValue(true);
        usuarioRepositorio.liberarOperador(usuario.getUid(), postoId, new RepositorioCallback<Void>() {
            @Override
            public void onSucesso(Void resultado) {
                carregando.setValue(false);
                mensagemSucesso.setValue(postoId != null
                        ? R.string.msg_cadastro_liberado_com_posto
                        : R.string.msg_cadastro_liberado_sem_posto);
            }

            @Override
            public void onErro(Exception e) {
                carregando.setValue(false);
                mensagemErro.setValue(ErrosFirebase.traduzir(e));
            }
        });
    }

    /** Libera como LOGÍSTICA, só depois de conferir a senha de quem está liberando. */
    public void liberarLogistica(Usuario usuario, String senha) {
        ConfirmacaoSenha.executar(authRepositorio, senha, carregando, mensagemErro, () ->
                usuarioRepositorio.liberarLogistica(usuario.getUid(),
                        callback(R.string.msg_cadastro_liberado_logistica)));
    }

    /** Recusa o cadastro (marca como excluído), depois de conferir a senha. */
    public void recusar(Usuario usuario, String senha) {
        ConfirmacaoSenha.executar(authRepositorio, senha, carregando, mensagemErro, () -> {
            FirebaseUser eu = authRepositorio.getUsuarioAtual();
            usuarioRepositorio.excluirColaborador(usuario.getUid(), eu != null ? eu.getUid() : null,
                    callback(R.string.msg_cadastro_recusado));
        });
    }

    private RepositorioCallback<Void> callback(int msgSucesso) {
        return new RepositorioCallback<Void>() {
            @Override
            public void onSucesso(Void resultado) {
                carregando.setValue(false);
                mensagemSucesso.setValue(msgSucesso);
            }

            @Override
            public void onErro(Exception e) {
                carregando.setValue(false);
                mensagemErro.setValue(ErrosFirebase.traduzir(e));
            }
        };
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        parar();
    }
}
