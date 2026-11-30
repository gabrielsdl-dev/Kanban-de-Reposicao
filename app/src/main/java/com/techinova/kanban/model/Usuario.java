package com.techinova.kanban.model;

import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.Exclude;
import com.techinova.kanban.util.Constantes;

/**
 * Documento usuarios/{uid}.
 * - nome/email: gravados pelo próprio usuário no cadastro (e no login, se faltarem).
 * - perfilSolicitado: o que a pessoa escolheu no cadastro ("operador" ou "logistica"). É só um pedido.
 * - perfil: quem libera é a logística (Cadastros pendentes) ou o console. O próprio usuário nunca grava.
 * - Sem perfil (e não excluído) = cadastro pendente de liberação.
 * - excluido: a logística excluiu o colaborador (com confirmação de senha). Ele não entra mais no app.
 */
public class Usuario {

    @DocumentId
    private String uid;
    private String nome;
    private String email;
    private String perfil;   // "operador" ou "logistica"
    private String perfilSolicitado; // pedido no cadastro
    private String postoId;  // só para operador; a logística vincula pelo formulário do posto
    private boolean excluido;

    /** Construtor vazio obrigatório para o Firestore (toObject). */
    public Usuario() {
    }

    public Usuario(String nome, String perfil, String postoId) {
        this.nome = nome;
        this.perfil = perfil;
        this.postoId = postoId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    /** Nome para mostrar na tela: nome, ou e-mail se o nome faltar, ou null se não houver nenhum. */
    @Exclude
    public String getNomeOuEmail() {
        if (nome != null && !nome.trim().isEmpty()) return nome.trim();
        if (email != null && !email.trim().isEmpty()) return email.trim();
        return null;
    }

    /** Cadastro feito, mas perfil ainda não liberado (e não foi excluído). */
    @Exclude
    public boolean isPendente() {
        return !excluido && (perfil == null || perfil.trim().isEmpty());
    }

    public String getPerfilSolicitado() {
        return perfilSolicitado;
    }

    public void setPerfilSolicitado(String perfilSolicitado) {
        this.perfilSolicitado = perfilSolicitado;
    }

    /** Pediu o perfil "logistica" no cadastro. */
    @Exclude
    public boolean isSolicitouLogistica() {
        return Constantes.PERFIL_LOGISTICA.equals(perfilSolicitado);
    }

    public boolean isExcluido() {
        return excluido;
    }

    public void setExcluido(boolean excluido) {
        this.excluido = excluido;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getPerfil() {
        return perfil;
    }

    public void setPerfil(String perfil) {
        this.perfil = perfil;
    }

    public String getPostoId() {
        return postoId;
    }

    public void setPostoId(String postoId) {
        this.postoId = postoId;
    }

    @Exclude
    public boolean isOperador() {
        return Constantes.PERFIL_OPERADOR.equals(perfil);
    }

    @Exclude
    public boolean isLogistica() {
        return Constantes.PERFIL_LOGISTICA.equals(perfil);
    }
}
