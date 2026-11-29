package com.techinova.kanban.util;

import android.content.Context;

import com.techinova.kanban.R;
import com.techinova.kanban.model.Usuario;

import java.util.Comparator;

/** Como mostrar um usuário na tela (nome, senão e-mail, senão "Usuário sem nome"). */
public final class NomeUsuario {

    private NomeUsuario() {
    }

    public static String exibir(Context context, Usuario u) {
        String nome = u.getNomeOuEmail();
        return nome != null ? nome : context.getString(R.string.usuario_sem_nome);
    }

    /** Ordena por nome/e-mail; quem não tem nenhum vai para o fim. */
    public static final Comparator<Usuario> POR_NOME = (a, b) -> {
        String na = a.getNomeOuEmail();
        String nb = b.getNomeOuEmail();
        if (na == null && nb == null) return 0;
        if (na == null) return 1;
        if (nb == null) return -1;
        return na.compareToIgnoreCase(nb);
    };
}
