package io.github.krsoliveira.rag.application.service;

import io.github.krsoliveira.rag.domain.exception.ConflitoDominioException;
import io.github.krsoliveira.rag.domain.exception.CredenciaisInvalidasException;
import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.ParTokens;
import io.github.krsoliveira.rag.domain.model.RefreshToken;
import io.github.krsoliveira.rag.domain.model.Usuario;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.PasswordHashPort;
import io.github.krsoliveira.rag.domain.port.RefreshTokenRepositoryPort;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

public class AutenticacaoService {

  public static final int SENHA_MINIMA = 10;
  public static final String MSG_CREDENCIAIS_INVALIDAS = "E-mail ou senha inválidos.";
  private static final int BYTES_REFRESH_TOKEN = 32;
  private static final SecureRandom RANDOM = new SecureRandom();

  private final UsuarioRepositoryPort usuarioRepository;
  private final RefreshTokenRepositoryPort refreshTokenRepository;
  private final PasswordHashPort passwordHashPort;
  private final TokenJwtPort tokenJwtPort;
  private final long refreshTtlSegundos;
  private final Clock clock;
  private final String hashDummy;

  public record ResultadoAutenticacao(Usuario usuario, ParTokens tokens) {}

  public AutenticacaoService(
      UsuarioRepositoryPort usuarioRepository,
      RefreshTokenRepositoryPort refreshTokenRepository,
      PasswordHashPort passwordHashPort,
      TokenJwtPort tokenJwtPort,
      long refreshTtlSegundos,
      Clock clock) {
    this.usuarioRepository = usuarioRepository;
    this.refreshTokenRepository = refreshTokenRepository;
    this.passwordHashPort = passwordHashPort;
    this.tokenJwtPort = tokenJwtPort;
    this.refreshTtlSegundos = refreshTtlSegundos;
    this.clock = clock;
    // Usado para equalizar o tempo de resposta quando o e-mail não existe.
    this.hashDummy = passwordHashPort.hash("DummySenha!Inexistente123");
  }

  public ResultadoAutenticacao registrar(String email, String nome, String senha) {
    String emailNorm = Usuario.normalizarEmail(email);
    validarPoliticaSenha(senha);

    if (usuarioRepository.buscarPorEmail(emailNorm).isPresent()) {
      throw new ConflitoDominioException("email_ja_cadastrado", "E-mail já cadastrado.");
    }

    Instant agora = clock.instant();
    Usuario novo =
        new Usuario(
            UuidV7.gerar(),
            emailNorm,
            nome,
            passwordHashPort.hash(senha),
            true,
            null,
            agora,
            agora);
    Usuario salvo = usuarioRepository.salvar(novo);
    ParTokens tokens = emitirParTokens(salvo, agora);
    return new ResultadoAutenticacao(salvo, tokens);
  }

  public ResultadoAutenticacao autenticar(String email, String senha) {
    String emailNorm = Usuario.normalizarEmail(email);
    String senhaSegura = senha == null ? "" : senha;

    Optional<Usuario> encontrado = usuarioRepository.buscarPorEmail(emailNorm);
    if (encontrado.isEmpty()) {
      passwordHashPort.confere(senhaSegura, hashDummy);
      throw new CredenciaisInvalidasException("credenciais_invalidas", MSG_CREDENCIAIS_INVALIDAS);
    }

    Usuario usuario = encontrado.get();
    // Confere a senha antes de verificar se a conta está ativa para evitar enumeração por tempo.
    boolean senhaCorreta = passwordHashPort.confere(senhaSegura, usuario.senhaHash());
    if (!senhaCorreta || !usuario.ativo()) {
      throw new CredenciaisInvalidasException("credenciais_invalidas", MSG_CREDENCIAIS_INVALIDAS);
    }

    Instant agora = clock.instant();
    ParTokens tokens = emitirParTokens(usuario, agora);
    return new ResultadoAutenticacao(usuario, tokens);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ParTokens renovar(String refreshTokenBruto) {
    if (refreshTokenBruto == null || refreshTokenBruto.isBlank()) {
      throw new CredenciaisInvalidasException(
          "refresh_token_invalido", "Refresh token inválido ou expirado.");
    }

    Instant agora = clock.instant();
    String hash = sha256Hex(refreshTokenBruto.trim());
    RefreshToken salvo =
        refreshTokenRepository
            .buscarPorHash(hash)
            .orElseThrow(() ->
                new CredenciaisInvalidasException(
                    "refresh_token_invalido", "Refresh token inválido ou expirado."));

    if (!salvo.estaAtivo(agora)) {
      throw new CredenciaisInvalidasException(
          "refresh_token_invalido", "Refresh token inválido ou expirado.");
    }

    Usuario usuario =
        usuarioRepository
            .buscarPorId(salvo.usuarioId())
            .filter(Usuario::ativo)
            .orElseThrow(() ->
                new CredenciaisInvalidasException(
                    "refresh_token_invalido", "Refresh token inválido ou expirado."));

    if (!refreshTokenRepository.revogarPorId(salvo.id(), agora)) {
      throw new CredenciaisInvalidasException(
          "refresh_token_invalido", "Refresh token inválido ou expirado.");
    }
    return emitirParTokens(usuario, agora);
  }

  public void sair(String refreshTokenBruto) {
    if (refreshTokenBruto == null || refreshTokenBruto.isBlank()) {
      return;
    }
    String hash = sha256Hex(refreshTokenBruto.trim());
    Instant agora = clock.instant();
    refreshTokenRepository
        .buscarPorHash(hash)
        .ifPresent(token -> refreshTokenRepository.revogarPorId(token.id(), agora));
  }

  public void alterarSenha(UUID usuarioId, String senhaAtual, String novaSenha) {
    Usuario usuario =
        usuarioRepository
            .buscarPorId(usuarioId)
            .orElseThrow(() ->
                new RecursoNaoEncontradoException(
                    "usuario_nao_encontrado", "Usuário não encontrado."));

    if (!passwordHashPort.confere(senhaAtual == null ? "" : senhaAtual, usuario.senhaHash())) {
      throw new CredenciaisInvalidasException("credenciais_invalidas", "Senha atual incorreta.");
    }

    validarPoliticaSenha(novaSenha);
    Instant agoraTruncado = clock.instant().truncatedTo(ChronoUnit.SECONDS);
    usuarioRepository.atualizarSenhaHash(
        usuarioId, passwordHashPort.hash(novaSenha), agoraTruncado);
    refreshTokenRepository.revogarTodosDoUsuario(usuarioId, agoraTruncado);
  }

  private ParTokens emitirParTokens(Usuario usuario, Instant agora) {
    String accessToken = tokenJwtPort.gerarAccessToken(usuario, agora);
    String refreshBruto = gerarRefreshTokenBruto();
    RefreshToken refreshEntity =
        new RefreshToken(
            UuidV7.gerar(),
            usuario.id(),
            sha256Hex(refreshBruto),
            agora.plusSeconds(refreshTtlSegundos),
            null,
            agora);
    refreshTokenRepository.salvar(refreshEntity);
    return new ParTokens(accessToken, refreshBruto, tokenJwtPort.accessTtlSegundos());
  }

  private void validarPoliticaSenha(String senha) {
    if (senha == null || senha.length() < SENHA_MINIMA) {
      throw new ValidacaoDominioException(
          "senha_fraca", "A senha deve ter ao menos " + SENHA_MINIMA + " caracteres.");
    }
    boolean temMaiuscula = senha.chars().anyMatch(Character::isUpperCase);
    boolean temMinuscula = senha.chars().anyMatch(Character::isLowerCase);
    boolean temDigito = senha.chars().anyMatch(Character::isDigit);
    if (!temMaiuscula || !temMinuscula || !temDigito) {
      throw new ValidacaoDominioException(
          "senha_fraca",
          "A senha deve conter ao menos uma letra maiúscula, uma minúscula e um dígito.");
    }
  }

  private String gerarRefreshTokenBruto() {
    byte[] bytes = new byte[BYTES_REFRESH_TOKEN];
    RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  public static String sha256Hex(String valor) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 indisponível na JVM.", e);
    }
  }
}
