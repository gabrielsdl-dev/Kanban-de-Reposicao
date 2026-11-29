package com.techinova.kanban.model;

public class MensagemChat {
    private final String texto;
    private final boolean doUsuario;

    public MensagemChat(String texto, boolean doUsuario){
        this.texto = texto;
        this.doUsuario = doUsuario;
    }

    public String getTexto() { return texto; }
    public boolean isDoUsuario() { return doUsuario; }
}
