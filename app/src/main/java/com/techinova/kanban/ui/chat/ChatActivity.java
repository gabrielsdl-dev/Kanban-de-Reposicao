package com.techinova.kanban.ui.chat;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.android.material.snackbar.Snackbar;
import com.techinova.kanban.databinding.ActivityChatBinding;
import com.techinova.kanban.model.MensagemChat;
import com.techinova.kanban.util.InsetsUtil;

public class ChatActivity extends AppCompatActivity {

    private ActivityChatBinding binding;
    private ChatAdapter adapter;
    private GenerativeModelFutures modelo;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        InsetsUtil.ativarEdgeToEdge(this);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        InsetsUtil.aplicar(binding.getRoot(), binding.appBar);
        setSupportActionBar(binding.toolbar);

        adapter = new ChatAdapter();
        binding.rvMensagens.setAdapter(adapter);

        GenerativeModel gm = FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel("gemini-2.5-flash");
        modelo = GenerativeModelFutures.from(gm);

        binding.btnEnviar.setOnClickListener(v -> enviar());
    }

    private void enviar() {
        String texto = binding.edtMensagem.getText().toString().trim();
        if (texto.isEmpty()) return;

        binding.edtMensagem.setText("");
        adicionar(new MensagemChat(texto, true));
        binding.btnEnviar.setEnabled(false);

        Content pergunta = new Content.Builder().addText(texto).build();
        ListenableFuture<GenerateContentResponse> futuro = modelo.generateContent(pergunta);

        Futures.addCallback(futuro, new FutureCallback<GenerateContentResponse>() {
            @Override
            public void onSuccess(GenerateContentResponse resposta) {
                String t = resposta.getText();
                adicionar(new MensagemChat(t != null ? t : "(sem resposta)", false));
                binding.btnEnviar.setEnabled(true);
            }

            @Override
            public void onFailure(Throwable erro) {
                Snackbar.make(binding.getRoot(), "Erro: " + erro.getMessage(),
                        Snackbar.LENGTH_LONG).show();
                binding.btnEnviar.setEnabled(true);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void adicionar(MensagemChat mensagem) {
        adapter.adicionar(mensagem);
        binding.rvMensagens.scrollToPosition(adapter.ultimaPosicao());
    }
}