package io.github.krsoliveira.rag.infrastructure.web;

import io.github.krsoliveira.rag.application.service.ChatRagService;
import io.github.krsoliveira.rag.application.service.ChatRagService.RespostaChat;
import io.github.krsoliveira.rag.domain.model.Conversa;
import io.github.krsoliveira.rag.domain.model.MensagemConversa;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.infrastructure.security.UsuarioAutenticado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ChatController {

  private final ChatRagService chatRagService;

  public ChatController(ChatRagService chatRagService) {
    this.chatRagService = chatRagService;
  }

  @PostMapping("/chat")
  public RespostaChat conversar(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @Valid @RequestBody ChatRequest request) {
    return chatRagService.responder(
        principal.usuarioId(),
        request.conversaId(),
        request.pergunta(),
        request.categoria(),
        request.topK());
  }

  @GetMapping("/conversas")
  public PaginaResultado<Conversa> listarConversas(
      @AuthenticationPrincipal UsuarioAutenticado principal,
      @RequestParam(value = "pagina", defaultValue = "0") int pagina,
      @RequestParam(value = "tamanho", defaultValue = "20") int tamanho) {
    return chatRagService.listarConversas(principal.usuarioId(), pagina, tamanho);
  }

  @GetMapping("/conversas/{id}/mensagens")
  public List<MensagemConversa> listarMensagens(
      @AuthenticationPrincipal UsuarioAutenticado principal, @PathVariable("id") UUID id) {
    return chatRagService.listarMensagens(principal.usuarioId(), id);
  }

  public record ChatRequest(
      UUID conversaId,
      @NotBlank @Size(max = 2000) String pergunta,
      @Size(max = 64) String categoria,
      @Min(1) @Max(20) Integer topK) {}
}
