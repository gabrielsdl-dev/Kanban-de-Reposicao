package com.techinova.kanban.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.techinova.kanban.R;
import com.techinova.kanban.databinding.ItemCadastroPendenteBinding;
import com.techinova.kanban.model.Usuario;
import com.techinova.kanban.util.Constantes;
import com.techinova.kanban.util.NomeUsuario;

import java.util.ArrayList;
import java.util.List;

/** Cadastros pendentes (item_cadastro_pendente.xml), com o perfil pedido e o botão Liberar. */
public class CadastrosPendentesAdapter extends RecyclerView.Adapter<CadastrosPendentesAdapter.ViewHolder> {

    public interface OnLiberarListener {
        void onLiberar(Usuario usuario);
    }

    private final List<Usuario> usuarios = new ArrayList<>();
    private final OnLiberarListener listener;

    public CadastrosPendentesAdapter(OnLiberarListener listener) {
        this.listener = listener;
    }

    public void submeterLista(List<Usuario> novos) {
        usuarios.clear();
        if (novos != null) usuarios.addAll(novos);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCadastroPendenteBinding b = ItemCadastroPendenteBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(b);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Usuario u = usuarios.get(position);
        ItemCadastroPendenteBinding b = holder.binding;

        b.txtNomeUsuario.setText(NomeUsuario.exibir(b.getRoot().getContext(), u));
        // E-mail embaixo, só se o nome existir (senão o e-mail já está no título)
        boolean temNome = u.getNome() != null && !u.getNome().trim().isEmpty();
        boolean temEmail = u.getEmail() != null && !u.getEmail().trim().isEmpty();
        if (temNome && temEmail) {
            b.txtEmailUsuario.setText(u.getEmail());
            b.txtEmailUsuario.setVisibility(View.VISIBLE);
        } else {
            b.txtEmailUsuario.setVisibility(View.GONE);
        }

        // Perfil que a pessoa pediu no cadastro (contas antigas não têm)
        int rotulo;
        if (Constantes.PERFIL_LOGISTICA.equals(u.getPerfilSolicitado())) {
            rotulo = R.string.perfil_logistica;
        } else if (Constantes.PERFIL_OPERADOR.equals(u.getPerfilSolicitado())) {
            rotulo = R.string.perfil_operador;
        } else {
            rotulo = R.string.perfil_nao_informado;
        }
        b.txtPerfilSolicitado.setText(b.getRoot().getContext().getString(
                R.string.pendente_perfil_pedido, b.getRoot().getContext().getString(rotulo)));

        b.btnLiberar.setOnClickListener(v -> {
            if (listener != null) listener.onLiberar(u);
        });
    }

    @Override
    public int getItemCount() {
        return usuarios.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemCadastroPendenteBinding binding;

        ViewHolder(ItemCadastroPendenteBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
