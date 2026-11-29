package com.techinova.kanban.ui.admin;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.techinova.kanban.databinding.ItemOperadorVinculadoBinding;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.NomeUsuario;

import java.util.ArrayList;
import java.util.List;

/** Operadores vinculados ao posto (item_operador_vinculado.xml), com botão desvincular. */
public class OperadoresVinculadosAdapter extends RecyclerView.Adapter<OperadoresVinculadosAdapter.ViewHolder> {

    public interface OnDesvincularListener {
        void onDesvincular(Usuario operador);
    }

    private final List<Usuario> operadores = new ArrayList<>();
    private final OnDesvincularListener listener;

    public OperadoresVinculadosAdapter(OnDesvincularListener listener) {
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
        ItemOperadorVinculadoBinding b = ItemOperadorVinculadoBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(b);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Usuario operador = operadores.get(position);
        holder.binding.txtNomeOperador.setText(NomeUsuario.exibir(holder.itemView.getContext(), operador));
        holder.binding.btnDesvincular.setOnClickListener(v -> {
            if (listener != null) listener.onDesvincular(operador);
        });
    }

    @Override
    public int getItemCount() {
        return operadores.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemOperadorVinculadoBinding binding;

        ViewHolder(ItemOperadorVinculadoBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
