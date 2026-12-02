package com.techinova.kanban.data;

import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue; //Ele é o import responsável por informar ao Firestore gravar a hora do servidor
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.WriteBatch;
import com.techinova.kanban.model.Cartao;
import com.techinova.kanban.model.Status;
import com.techinova.kanban.util.Constantes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * C2-C6: cartões de reposição (coleção "cartoes") e histórico ("historico").
 *
 * Responsáveis:
 *  - Pessoa B: abrir(), ouvirDoPosto(), confirmar()
 *  - Pessoa C: ouvirPorStatus(), avancarStatus()
 *
 * Compatível com firestore.rules:
 *  - create: só operador, do próprio posto, status "aberto", id = postoId_insumoId, abertoPor = uid
 *  - update: só logística, aberto -> em_rota ou em_rota -> entregue
 *  - delete: só operador do posto, quando status == "entregue" (feito junto com o create em historico)
 */
public class CartaoRepository {

    private final FirebaseFirestore db;

    public CartaoRepository() {
        this.db = FirebaseFirestore.getInstance();
    }

    /** C3: id do documento do cartão = postoId_insumoId. (Pronto: é a convenção do projeto.) */
    public static String gerarId(String postoId, String insumoId) {
        return postoId + Constantes.SEPARADOR_ID_CARTAO + insumoId;
    }

    /**
     * C2 + C3: abre um cartão com TRANSAÇÃO, garantindo que não haja dois do mesmo insumo no posto.
     *
     * Como funciona:
     *  1. O id do documento é postoId_insumoId. Então "o pedido do parafuso M8 no posto Montagem 3"
     *     sempre cai no MESMO documento.
     *  2. Dentro da transação, lemos esse documento. Se ele já existe, há um pedido em andamento:
     *     lançamos uma exceção com o código ALREADY_EXISTS e nada é gravado.
     *  3. Se não existe, gravamos o cartão. abertoEm fica null e o @ServerTimestamp do Cartao faz o
     *     servidor preencher com o horário dele (não o do celular).
     *
     * Por que transação e não "get() e depois set()"? Porque dois celulares poderiam ler "não existe"
     * ao mesmo tempo e os dois gravariam. Na transação, o Firestore refaz a leitura se o documento
     * mudou no meio do caminho, então só um consegue criar.
     */
    public void abrir(Cartao cartao, RepositorioCallback<Void> callback) {
        DocumentReference ref = db.collection(Constantes.COL_CARTOES)
                .document(gerarId(cartao.getPostoId(), cartao.getInsumoId()));

        db.runTransaction((Transaction.Function<Void>) transaction -> {
                    DocumentSnapshot snapshot = transaction.get(ref);
                    if (snapshot.exists()) {
                        throw new FirebaseFirestoreException(
                                Constantes.MSG_CARTAO_DUPLICADO,
                                FirebaseFirestoreException.Code.ALREADY_EXISTS);
                    }
                    cartao.setStatus(Status.ABERTO);
                    cartao.setAbertoEm(null); // o servidor preenche (@ServerTimestamp)
                    transaction.set(ref, cartao);
                    return null;
                })
                .addOnSuccessListener(x -> callback.onSucesso(null))
                .addOnFailureListener(callback::onErro);
    }

    /**
     * C4 + NC2: escuta os cartões de UMA coluna do quadro, em tempo real.
     * Ordem: mais urgente primeiro; empate -> o que está aberto há mais tempo primeiro.
     * Precisa do índice composto (firestore.indexes.json): status ASC + urgencia DESC + abertoEm ASC.
     *
     * @return o ListenerRegistration, que deve ser removido no onStop().
     */
    @Nullable
    public ListenerRegistration ouvirPorStatus(String status, RepositorioCallback<List<Cartao>> callback) {
        return db.collection(Constantes.COL_CARTOES)
                .whereEqualTo(Constantes.CAMPO_STATUS, status)
                .orderBy(Constantes.CAMPO_URGENCIA, Query.Direction.DESCENDING)
                .orderBy(Constantes.CAMPO_ABERTO_EM, Query.Direction.ASCENDING)
                .addSnapshotListener((snap, erro) -> {
                    if(erro != null) {
                        callback.onErro(erro);
                        return;
                    }
                    if(snap != null) {
                        callback.onSucesso(snap.toObjects(Cartao.class));
                    }
                });
    }

    /**
     * C5 + NC2: escuta os cartões do posto do operador (todas as etapas), em tempo real.
     * Usa o índice composto postoId ASC + abertoEm ASC (está no firestore.indexes.json).
     *
     * @return o ListenerRegistration, que a tela remove no onStop() com .remove().
     */
    @Nullable
    public ListenerRegistration ouvirDoPosto(String postoId, RepositorioCallback<List<Cartao>> callback) {
        return db.collection(Constantes.COL_CARTOES)
                .whereEqualTo(Constantes.CAMPO_POSTO_ID, postoId)
                .orderBy(Constantes.CAMPO_ABERTO_EM)
                .addSnapshotListener((snapshot, erro) -> {
                    if (erro != null) {
                        callback.onErro(erro);
                        return;
                    }
                    if (snapshot == null) return;
                    callback.onSucesso(converter(snapshot.getDocuments()));
                });
    }

    /**
     * Converte os documentos em Cartao. ESTIMATE: enquanto o horário do servidor ainda não chegou
     * (cartão acabou de ser criado), usa uma estimativa local em vez de null.
     */
    private static List<Cartao> converter(List<DocumentSnapshot> documentos) {
        List<Cartao> lista = new ArrayList<>();
        for (DocumentSnapshot doc : documentos) {
            Cartao cartao = doc.toObject(Cartao.class, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
            if (cartao != null) lista.add(cartao);
        }
        return lista;
    }

    /**
     * C4 + C6: logística move o cartão para a próxima coluna e grava o horário da mudança.
     *  aberto  -> em_rota  : grava emRotaEm + quem pegou o pedido (emRotaPor / emRotaPorNome)
     *  em_rota -> entregue : grava entregueEm
     *  entregue            : não faz nada (só o operador encerra, em confirmar()).
     *
     * Com TRANSAÇÃO, porque várias pessoas da logística olham o mesmo quadro: lê o status ATUAL
     * no servidor e só grava se ainda for o que esta tela mostrava. Se outra pessoa já mexeu
     * (ou o operador já encerrou), lança ABORTED com MSG_CARTAO_JA_ATUALIZADO e nada é gravado.
     *
     * @param meuUid  uid de quem está logado (vai em emRotaPor)
     * @param meuNome nome de quem está logado (vai em emRotaPorNome, mostrado no cartão)
     */
    public void avancarStatus(Cartao cartao, String meuUid, String meuNome, RepositorioCallback<Void> callback) {
        String statusNaTela = cartao.getStatus();
        String proximo = Status.proximo(statusNaTela);
        if(proximo == null) return; //Confere se já foi entregue, caso sim, não tem para onde mais avançar o cartão

        DocumentReference ref = db.collection(Constantes.COL_CARTOES).document(cartao.getId());

        db.runTransaction((Transaction.Function<Void>) transaction -> {
                    DocumentSnapshot atual = transaction.get(ref);
                    if (!atual.exists() || !statusNaTela.equals(atual.getString(Constantes.CAMPO_STATUS))) {
                        throw new FirebaseFirestoreException(
                                Constantes.MSG_CARTAO_JA_ATUALIZADO,
                                FirebaseFirestoreException.Code.ABORTED);
                    }

                    Map<String, Object> dados = new HashMap<>();
                    dados.put(Constantes.CAMPO_STATUS, proximo);
                    if (Status.EM_ROTA.equals(proximo)) {
                        dados.put(Constantes.CAMPO_EM_ROTA_EM, FieldValue.serverTimestamp());
                        dados.put(Constantes.CAMPO_EM_ROTA_POR, meuUid);
                        dados.put(Constantes.CAMPO_EM_ROTA_POR_NOME, meuNome);
                    } else {
                        dados.put(Constantes.CAMPO_ENTREGUE_EM, FieldValue.serverTimestamp());
                    }
                    transaction.update(ref, dados);
                    return null;
                })
                .addOnSuccessListener(x -> callback.onSucesso(null))
                .addOnFailureListener(callback::onErro);
    }

    /** O erro veio de outra pessoa ter mexido no cartão antes (ver avancarStatus). */
    public static boolean isJaAtualizado(Exception e) {
        return e instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.ABORTED;
    }

    /**
     * C5: operador confirma o recebimento. Com WriteBatch (tudo ou nada):
     *  1) set em historico/{autoId} com todos os campos + concluidoEm (horário do servidor)
     *  2) delete em cartoes/{postoId_insumoId}
     * Assim o mesmo insumo pode ser pedido de novo (o id fica livre) e o histórico fica guardado.
     * Se uma das duas operações falhar, nenhuma acontece: nunca fica cartão "pela metade".
     */
    public void confirmar(Cartao cartao, RepositorioCallback<Void> callback) {
        if (!Status.ENTREGUE.equals(cartao.getStatus()) || cartao.getId() == null) {
            // As regras também recusariam; avisamos antes para não gastar uma ida ao servidor.
            callback.onErro(new IllegalStateException("Só é possível confirmar um cartão entregue"));
            return;
        }

        WriteBatch batch = db.batch();
        DocumentReference historicoRef = db.collection(Constantes.COL_HISTORICO).document(); // id automático
        DocumentReference cartaoRef = db.collection(Constantes.COL_CARTOES).document(cartao.getId());

        batch.set(historicoRef, cartao.toHistoricoMap()); // já inclui concluidoEm = serverTimestamp
        batch.delete(cartaoRef);

        batch.commit()
                .addOnSuccessListener(x -> callback.onSucesso(null))
                .addOnFailureListener(callback::onErro);
    }

    /**
     * Chat: pedidos já concluídos do posto (coleção "historico"), os 10 mais recentes.
     * Filtra só por postoId (índice automático) e ordena no app pela data de conclusão,
     * assim não precisa criar índice composto novo.
     * As regras do Firestore precisam deixar o operador do posto LER o historico.
     */
    public void buscarHistoricoDoPosto(String postoId, RepositorioCallback<List<Cartao>> callback) {
        db.collection(Constantes.COL_HISTORICO)
                .whereEqualTo(Constantes.CAMPO_POSTO_ID, postoId)
                .get()
                .addOnSuccessListener(snap -> {
                    List<DocumentSnapshot> docs = new ArrayList<>(snap.getDocuments());
                    // mais recente primeiro, pela data de conclusão
                    Collections.sort(docs, (a, b) -> {
                        Timestamp ta = a.getTimestamp(Constantes.CAMPO_CONCLUIDO_EM);
                        Timestamp tb = b.getTimestamp(Constantes.CAMPO_CONCLUIDO_EM);
                        if (ta == null && tb == null) return 0;
                        if (ta == null) return 1;
                        if (tb == null) return -1;
                        return tb.compareTo(ta);
                    });
                    List<Cartao> lista = new ArrayList<>();
                    for (int i = 0; i < docs.size() && i < 10; i++) {
                        Cartao c = docs.get(i).toObject(Cartao.class);
                        if (c != null) lista.add(c);
                    }
                    callback.onSucesso(lista);
                })
                .addOnFailureListener(callback::onErro);
    }
}