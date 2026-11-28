package com.techinova.kanban.ui.admin;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.google.firebase.firestore.ListenerRegistration;
import com.techinova.kanban.R;
import com.techinova.kanban.data.PostoRepository;
import com.techinova.kanban.data.RepositorioCallback;
import com.techinova.kanban.data.UsuarioRepository;
import com.techinova.kanban.model.Posto;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.ErrosFirebase;
import com.techinova.kanban.util.NomeUsuario;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vínculo de operadores já cadastrados a um posto (seção "Operadores do posto" do PostoFormActivity).
 * Só funciona em modo edição: o posto precisa já existir (ter id).
 */
public class OperadoresPostoViewModel extends ViewModel {

    private final UsuarioRepository usuarioRepositorio = new UsuarioRepository();
    private final PostoRepository postoRepositorio = new PostoRepository();

    private String postoId;

    /** Todos os operadores (perfil "operador"), ordenados pelo nome. */
    private final MutableLiveData<List<Usuario>> operadores = new MutableLiveData<>(new ArrayList<>());
    /** Operadores vinculados ao posto em edição. */
    private final MutableLiveData<List<Usuario>> vinculados = new MutableLiveData<>(new ArrayList<>());
    /** postoId -> nome, para mostrar em qual posto o operador está hoje. */
    private final Map<String, String> nomesPostos = new HashMap<>();

    private ListenerRegistration registroOperadores;
    private ListenerRegistration registroPostos;

    private final MutableLiveData<Boolean> carregando = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> mensagemErro = new MutableLiveData<>();
    private final MutableLiveData<Integer> mensagemSucesso = new MutableLiveData<>();

    public void setPostoId(String postoId) {
        this.postoId = postoId;
    }

    public LiveData<List<Usuario>> getVinculados() {
        return vinculados;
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

    // ================= Listeners (NC2) =================

    /** Chamar no onStart(). */
    public void ouvir() {
        if (postoId == null) return;
        parar();

        registroOperadores = usuarioRepositorio.ouvirOperadores(new RepositorioCallback<List<Usuario>>() {
            @Override
            public void onSucesso(List<Usuario> lista) {
                List<Usuario> ordenada = new ArrayList<>(lista);
                Collections.sort(ordenada, NomeUsuario.POR_NOME);
                operadores.setValue(ordenada);

                List<Usuario> doPosto = new ArrayList<>();
                for (Usuario u : ordenada) {
                    if (postoId.equals(u.getPostoId())) doPosto.add(u);
                }
                vinculados.setValue(doPosto);
            }

            @Override
            public void onErro(Exception e) {
                mensagemErro.setValue(ErrosFirebase.traduzir(e));
            }
        });

        registroPostos = postoRepositorio.ouvirPostos(new RepositorioCallback<List<Posto>>() {
            @Override
            public void onSucesso(List<Posto> lista) {
                nomesPostos.clear();
                for (Posto p : lista) nomesPostos.put(p.getId(), p.getNome());
            }

            @Override
            public void onErro(Exception e) {
                // Só serve para exibir o nome do posto atual; sem ele o vínculo continua funcionando.
            }
        });
    }

    /** Chamar no onStop(). */
    public void parar() {
        if (registroOperadores != null) {
            registroOperadores.remove();
            registroOperadores = null;
        }
        if (registroPostos != null) {
            registroPostos.remove();
            registroPostos = null;
        }
    }

    // ================= Ações =================

    /** Operadores que ainda NÃO estão neste posto (sem posto ou em outro posto). */
    public List<Usuario> operadoresDisponiveis() {
        List<Usuario> resultado = new ArrayList<>();
        List<Usuario> todos = operadores.getValue();
        if (todos == null) return resultado;
        for (Usuario u : todos) {
            if (!postoIdIgual(u)) resultado.add(u);
        }
        return resultado;
    }

    /** Nome do posto em que o operador está hoje, ou null se ele não tem posto (ou o posto não existe mais). */
    public String nomePostoAtual(Usuario u) {
        if (u.getPostoId() == null) return null;
        return nomesPostos.get(u.getPostoId());
    }

    public void vincular(Usuario operador) {
        if (postoId == null || operador == null) return;
        carregando.setValue(true);
        usuarioRepositorio.vincularPosto(operador.getUid(), postoId, callback(R.string.msg_operador_vinculado));
    }

    public void desvincular(Usuario operador) {
        if (operador == null) return;
        carregando.setValue(true);
        usuarioRepositorio.desvincularPosto(operador.getUid(), callback(R.string.msg_operador_desvinculado));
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

    private boolean postoIdIgual(Usuario u) {
        return postoId != null && postoId.equals(u.getPostoId());
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        parar();
    }
}
