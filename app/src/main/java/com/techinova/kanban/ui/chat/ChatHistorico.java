package com.techinova.kanban.ui.chat;

import com.techinova.kanban.model.MensagemChat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class ChatHistorico {

    private static final List<MensagemChat> mensagens = new ArrayList<>();
    private static String donoUid;

    private ChatHistorico() {
    }

    public static void prepararPara(String uid) {
        if (!Objects.equals(donoUid, uid)) {
            mensagens.clear();
            donoUid = uid;
        }
    }

    public static List<MensagemChat> getMensagens() {
        return mensagens;
    }

    public static void adicionar(MensagemChat mensagem) {
        mensagens.add(mensagem);
    }
}