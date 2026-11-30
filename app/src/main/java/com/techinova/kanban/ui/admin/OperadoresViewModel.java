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

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lista de operadores (OperadoresActivity): busca por nome/e-mail, filtro "sem posto",
 * troca de posto e exclusão (com senha). O texto da busca e o filtro ficam aqui (NC7).
 */
public class OperadoresViewModel extends ViewModel {

    private final UsuarioRepository usuarioRepositorio = new UsuarioRepository();
    private final PostoRepository postoRepositorio = new PostoRepository();
    private final AuthRepository authRepositorio = new AuthRepository();

    /** Todos os operadores, ordenados pelo nome. */
    private List<Usuario> todos = new ArrayList<>();
    /** O que a lista mostra (depois da busca e do filtro). */
    private final MutableLiveData<List<Usuario>> filtrados = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<Posto>> postos = new MutableLiveData<>(new ArrayList<>());
    /** postoId -> nome. */
    private final Map<String, String> nomesPostos = new HashMap<>();

    private String busca = "";
    private boolean somenteSemPosto = false;

    private final MutableLiveData<Boolean> carregando = new MutableLiveData<>(false);
    private final MutableLiveData<Integer> mensagemErro = new MutableLiveData<>();
    private final MutableLiveData<Integer> mensagemSucesso = new MutableLiveData<>();

    private ListenerRegistration registroOperadores;
    private ListenerRegistration registroPostos;

    public LiveData<List<Usuario>> getFiltrados() {
        return filtrados;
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

    /** Há operadores cadastrados (para diferenciar "nenhum operador" de "nada encontrado na busca"). */
    public boolean temOperadores() {
        return !todos.isEmpty();
    }

    // ================= Listeners (NC2) =================

    /** Chamar no onStart(). */
    public void ouvir() {
        parar();
        registroOperadores = usuarioRepositorio.ouvirOperadores(new RepositorioCallback<List<Usuario>>() {
            @Override
            public void onSucesso(List<Usuario> lista) {
                List<Usuario> ordenada = new ArrayList<>(lista);
                Collections.sort(ordenada, NomeUsuario.POR_NOME);
                todos = ordenada;
                aplicarFiltro();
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
                postos.setValue(lista);
                aplicarFiltro(); // atualiza o nome do posto mostrado e o filtro "sem posto"
            }

            @Override
            public void onErro(Exception e) {
                mensagemErro.setValue(ErrosFirebase.traduzir(e));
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

    // ================= Busca e filtro =================

    public void setBusca(@Nullable String texto) {
        busca = texto == null ? "" : texto;
        aplicarFiltro();
    }

    public void setSomenteSemPosto(boolean somente) {
        somenteSemPosto = somente;
        aplicarFiltro();
    }

    private void aplicarFiltro() {
        String termo = normalizar(busca);
        List<Usuario> resultado = new ArrayList<>();
        for (Usuario u : todos) {
            if (somenteSemPosto && nomePosto(u) != null) continue;
            if (!termo.isEmpty()) {
                String nome = normalizar(u.getNome());
                String email = normalizar(u.getEmail());
                if (!nome.contains(termo) && !email.contains(termo)) continue;
            }
            resultado.add(u);
        }
        filtrados.setValue(resultado);
    }

    /** Minúsculo e sem acento, para "joao" achar "João". */
    private static String normalizar(@Nullable String s) {
        if (s == null) return "";
        String semAcento = Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toLowerCase(Locale.ROOT);
    }

    /**
     * Nome do posto do operador, ou null se ele não tem posto.
     * Um postoId que não existe mais também conta como "sem posto".
     */
    @Nullable
    public String nomePosto(Usuario u) {
        if (u.getPostoId() == null) return null;
        return nomesPostos.get(u.getPostoId());
    }

    // ================= Ações =================

    /** Troca o posto do operador; postoId null = deixar sem posto. */
    public void trocarPosto(Usuario operador, @Nullable String postoId) {
        carregando.setValue(true);
        if (postoId == null) {
            usuarioRepositorio.desvincularPosto(operador.getUid(), callback(R.string.msg_operador_desvinculado));
        } else {
            usuarioRepositorio.vincularPosto(operador.getUid(), postoId, callback(R.string.msg_operador_vinculado));
        }
    }

    /** Exclui (bloqueia) o operador, depois de conferir a senha de quem está logado. */
    public void excluir(Usuario operador, String senha) {
        ConfirmacaoSenha.executar(authRepositorio, senha, carregando, mensagemErro, () -> {
            FirebaseUser eu = authRepositorio.getUsuarioAtual();
            usuarioRepositorio.excluirColaborador(operador.getUid(), eu != null ? eu.getUid() : null,
                    callback(R.string.msg_operador_excluido));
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
