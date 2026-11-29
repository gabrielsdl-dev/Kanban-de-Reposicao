package com.techinova.kanban.ui.chat;

import android.graphics.Color;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.techinova.kanban.databinding.ItemMensagemChatBinding;
import com.techinova.kanban.model.MensagemChat;

import java.util.ArrayList;
import java.util.List;

public class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.ViewHolder> {

    private final List<MensagemChat> mensagens = new ArrayList<>();

    public void adicionar(MensagemChat mensagem) {
        mensagens.add(mensagem);
        notifyItemInserted(mensagens.size() - 1);
    }

    public int ultimaPosicao() {
        return mensagens.size() - 1;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemMensagemChatBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MensagemChat m = mensagens.get(position);
        ItemMensagemChatBinding b = holder.binding;

        b.txtMensagem.setText(m.getTexto());

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) b.txtMensagem.getLayoutParams();
        if (m.isDoUsuario()) {
            lp.gravity = Gravity.END;
            b.txtMensagem.setBackgroundColor(Color.parseColor("#BBDEFB"));
        } else {
            lp.gravity = Gravity.START;
            b.txtMensagem.setBackgroundColor(Color.parseColor("#E0E0E0"));
        }
        b.txtMensagem.setTextColor(Color.BLACK);
        b.txtMensagem.setLayoutParams(lp);
    }

    public void definirLista(List<MensagemChat> novas) {
        mensagens.clear();
        mensagens.addAll(novas);
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return mensagens.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ItemMensagemChatBinding binding;

        ViewHolder(ItemMensagemChatBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}