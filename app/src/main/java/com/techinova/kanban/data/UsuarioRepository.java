package com.techinova.kanban.data;

import androidx.annotation.Nullable;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.Constantes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ações da logística sobre usuarios/{uid}:
 *  - liberar um cadastro pendente como "operador" (perfil "logistica" continua só pelo console);
 *  - vincular/desvincular um operador a um posto (campo postoId).
 */
public class UsuarioRepository {

    private final FirebaseFirestore db;

    public UsuarioRepository() {
        this.db = FirebaseFirestore.getInstance();
    }

    /**
     * Escuta em tempo real todos os usuários com perfil "operador".
     * (Ordenação por nome é feita no ViewModel, para não precisar de índice composto.)
     *
     * @return o ListenerRegistration, que DEVE ser removido no onStop() com .remove().
     */
    @Nullable
    public ListenerRegistration ouvirOperadores(RepositorioCallback<List<Usuario>> callback) {
        return db.collection(Constantes.COL_USUARIOS)
                .whereEqualTo(Constantes.CAMPO_PERFIL, Constantes.PERFIL_OPERADOR)
                .addSnapshotListener((snap, erro) -> {
                    if (erro != null) {
                        callback.onErro(erro);
                        return;
                    }
                    if (snap != null) {
                        callback.onSucesso(snap.toObjects(Usuario.class));
                    }
                });
    }

    /**
     * Escuta os cadastros pendentes: usuários sem perfil.
     * O Firestore não consegue filtrar "campo ausente", então escuta todos e filtra aqui.
     */
    @Nullable
    public ListenerRegistration ouvirPendentes(RepositorioCallback<List<Usuario>> callback) {
        return db.collection(Constantes.COL_USUARIOS)
                .addSnapshotListener((snap, erro) -> {
                    if (erro != null) {
                        callback.onErro(erro);
                        return;
                    }
                    if (snap != null) {
                        List<Usuario> pendentes = new ArrayList<>();
                        for (Usuario u : snap.toObjects(Usuario.class)) {
                            if (u.isPendente()) pendentes.add(u);
                        }
                        callback.onSucesso(pendentes);
                    }
                });
    }

    /**
     * Libera o cadastro como OPERADOR (perfil "logistica" continua só pelo console).
     *
     * @param postoId posto já escolhido, ou null para vincular depois.
     */
    public void liberarOperador(String uid, @Nullable String postoId, RepositorioCallback<Void> callback) {
        Map<String, Object> dados = new HashMap<>();
        dados.put(Constantes.CAMPO_PERFIL, Constantes.PERFIL_OPERADOR);
        if (postoId != null) dados.put(Constantes.CAMPO_POSTO_ID, postoId);

        db.collection(Constantes.COL_USUARIOS)
                .document(uid)
                .update(dados)
                .addOnSuccessListener(unused -> callback.onSucesso(null))
                .addOnFailureListener(callback::onErro);
    }

    /** Vincula o operador ao posto (se ele já estava em outro posto, é movido). */
    public void vincularPosto(String uid, String postoId, RepositorioCallback<Void> callback) {
        db.collection(Constantes.COL_USUARIOS)
                .document(uid)
                .update(Constantes.CAMPO_POSTO_ID, postoId)
                .addOnSuccessListener(unused -> callback.onSucesso(null))
                .addOnFailureListener(callback::onErro);
    }

    /** Remove o vínculo do operador (ele passa a ver o aviso "não vinculado a nenhum posto"). */
    public void desvincularPosto(String uid, RepositorioCallback<Void> callback) {
        db.collection(Constantes.COL_USUARIOS)
                .document(uid)
                .update(Constantes.CAMPO_POSTO_ID, FieldValue.delete())
                .addOnSuccessListener(unused -> callback.onSucesso(null))
                .addOnFailureListener(callback::onErro);
    }
}
