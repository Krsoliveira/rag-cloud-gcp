package io.github.krsoliveira.rag.domain.port;

import io.github.krsoliveira.rag.domain.model.Conversa;
import io.github.krsoliveira.rag.domain.model.MensagemConversa;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversaRepositoryPort {

  Conversa criar(Conversa conversa);

  Optional<Conversa> buscarPorIdEUsuario(UUID conversaId, UUID usuarioId);

  PaginaResultado<Conversa> listarPorUsuarioPaginado(UUID usuarioId, int pagina, int tamanho);

  MensagemConversa salvarMensagem(MensagemConversa mensagem);

  List<MensagemConversa> listarMensagensPorConversaEUsuario(
      UUID usuarioId, UUID conversaId, int limite);
}
