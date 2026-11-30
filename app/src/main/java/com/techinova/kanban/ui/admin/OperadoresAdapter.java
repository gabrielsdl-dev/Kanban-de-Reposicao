package com.techinova.kanban.ui.admin;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import com.techinova.kanban.R;
import com.techinova.kanban.databinding.ItemOperadorBinding;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.NomeUsuario;

import java.util.ArrayList;
import java.util.List;

/** Lista de operadores (item_operador.xml): nome, e-mail e posto (ou "Sem posto" em destaque). */
public class OperadoresAdapter extends RecyclerView.Adapter<OperadoresAdapter.ViewHolder> {

    public interface OnOperadorClickListener {
        void onOperadorClick(Usuario operador);
    }

    /** Diz o nome do posto do operador (o adapter não conhece a lista de postos). */
    public interface NomePosto {
        String de(Usuario operador);
    }

    private final List<Usuario> operadores = new ArrayList<>();
    private final OnOperadorClickListener listener;
    private final NomePosto nomePosto;

    public OperadoresAdapter(NomePosto nomePosto, OnOperadorClickListener listener) {
        this.nomePosto = nomePosto;
        this.listener = listener;
    }

    public void submeterLista(List<Usuario> novos) {
        operadores.clear();
        if (novos != null) operadores.addAll(novos);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOperadorBinding b = ItemOperadorBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(b);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Usuario u = operadores.get(position);
        ItemOperadorBinding b = holder.binding;
        Context ctx = b.getRoot().getContext();

        b.txtNomeOperador.setText(NomeUsuario.exibir(ctx, u));

        boolean temNome = u.getNome() != null && !u.getNome().trim().isEmpty();
        boolean temEmail = u.getEmail() != null && !u.getEmail().trim().isEmpty();
        if (temNome && temEmail) {
            b.txtEmailOperador.setText(u.getEmail());
            b.txtEmailOperador.setVisibility(View.VISIBLE);
        } else {
            b.txtEmailOperador.setVisibility(View.GONE);
        }

        String posto = nomePosto.de(u);
        int cor;
        if (posto != null) {
            b.txtPostoOperador.setText(posto);
            cor = MaterialColors.getColor(b.txtPostoOperador, com.google.android.material.R.attr.colorOnSurfaceVariant);
        } else {
            b.txtPostoOperador.setText(R.string.operador_sem_posto);
            cor = ContextCompat.getColor(ctx, R.color.laranja_alta);
        }
        b.txtPostoOperador.setTextColor(cor);
        TextViewCompat.setCompoundDrawableTintList(b.txtPostoOperador, ColorStateList.valueOf(cor));

        b.cardOperador.setOnClickListener(v -> {
            if (listener != null) listener.onOperadorClick(u);
        });
    }

    @Override
    public int getItemCount() {
        return operadores.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemOperadorBinding binding;

        ViewHolder(ItemOperadorBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
