package com.techinova.kanban.data;

import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;
import com.techinova.kanban.model.Insumo;
import com.techinova.kanban.model.Posto;
import com.techinova.kanban.util.Constantes;

import java.util.List;
import java.util.UUID;

/**
 * C1: postos de trabalho e seus insumos (coleção "postos").
 * Responsável: Pessoa A. (buscarPorId também é usado pela Pessoa B na tela Novo cartão.)
 */
public class PostoRepository {

    private final FirebaseFirestore db;

    public PostoRepository() {
        this.db = FirebaseFirestore.getInstance();
    }

    /**
     * NC2: escuta a lista de postos em tempo real, ordenada pelo nome.
     *
     * @return o ListenerRegistration, que a tela/ViewModel DEVE remover no onStop() com .remove().
     */
    @Nullable
    public ListenerRegistration ouvirPostos(RepositorioCallback<List<Posto>> callback) {
        return db.collection(Constantes.COL_POSTOS)
                .orderBy(Constantes.CAMPO_NOME)
                .addSnapshotListener((snap, erro) -> {
                    if (erro != null) {
                        callback.onErro(erro);
                        return;
                    }
                    if (snap != null) {
                        callback.onSucesso(snap.toObjects(Posto.class));
                    }
                });
    }

    /**
     * Cria (posto.getId() == null) ou atualiza (id preenchido) o posto.
     * Só a logística consegue: as regras recusam escrita de operador (critério de aceite C1).
     */
    public void salvar(Posto posto, RepositorioCallback<Void> callback) {
        if (posto.getInsumos() != null) {
            for (Insumo insumo : posto.getInsumos()) {
                if (insumo.getId() == null || insumo.getId().trim().isEmpty()) {
                    insumo.setId(UUID.randomUUID().toString());
                }
            }
        }

        if (posto.getId() == null || posto.getId().trim().isEmpty()) {
            db.collection(Constantes.COL_POSTOS)
                    .add(posto)
                    .addOnSuccessListener(docRef -> callback.onSucesso(null))
                    .addOnFailureListener(callback::onErro);
        } else {
            db.collection(Constantes.COL_POSTOS)
                    .document(posto.getId())
                    .set(posto)
                    .addOnSuccessListener(unused -> callback.onSucesso(null))
                    .addOnFailureListener(callback::onErro);
        }
    }

    /** Recusa de exclusão: o posto ainda tem pedidos (cartões) em andamento. */
    public static class PostoComPedidosException extends Exception {
        public PostoComPedidosException() {
            super("O posto tem pedidos em andamento");
        }
    }

    /**
     * Exclui o posto. A tela confirma a senha ANTES de chamar este método.
     *  1. Se ainda houver cartões do posto (aberto, em rota ou entregue sem confirmação),
     *     recusa com PostoComPedidosException, para nenhum pedido ficar órfão.
     *  2. Num único batch: apaga o posto e desvincula os operadores que estavam nele
     *     (senão ficariam com um postoId que não existe mais).
     * O histórico não é apagado: ele já guarda o nome do posto.
     */
    public void excluir(String postoId, RepositorioCallback<Void> callback) {
        db.collection(Constantes.COL_CARTOES)
                .whereEqualTo(Constantes.CAMPO_POSTO_ID, postoId)
                .limit(1)
                .get()
                .addOnSuccessListener(cartoes -> {
                    if (!cartoes.isEmpty()) {
                        callback.onErro(new PostoComPedidosException());
                        return;
                    }
                    db.collection(Constantes.COL_USUARIOS)
                            .whereEqualTo(Constantes.CAMPO_POSTO_ID, postoId)
                            .get()
                            .addOnSuccessListener(operadores -> {
                                WriteBatch batch = db.batch();
                                for (DocumentSnapshot doc : operadores.getDocuments()) {
                                    batch.update(doc.getReference(), Constantes.CAMPO_POSTO_ID, FieldValue.delete());
                                }
                                batch.delete(db.collection(Constantes.COL_POSTOS).document(postoId));
                                batch.commit()
                                        .addOnSuccessListener(unused -> callback.onSucesso(null))
                                        .addOnFailureListener(callback::onErro);
                            })
                            .addOnFailureListener(callback::onErro);
                })
                .addOnFailureListener(callback::onErro);
    }

    /** Busca um posto pelo id (formulário de edição e tela Novo cartão do operador). */
    public void buscarPorId(String postoId, RepositorioCallback<Posto> callback) {
        db.collection(Constantes.COL_POSTOS)
                .document(postoId)
                .get()
                .addOnSuccessListener(doc -> callback.onSucesso(doc.toObject(Posto.class)))
                .addOnFailureListener(callback::onErro);
    }
}