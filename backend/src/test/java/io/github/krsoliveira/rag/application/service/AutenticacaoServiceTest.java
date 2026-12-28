package io.github.krsoliveira.rag.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.krsoliveira.rag.domain.exception.ConflitoDominioException;
import io.github.krsoliveira.rag.domain.exception.CredenciaisInvalidasException;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.ParTokens;
import io.github.krsoliveira.rag.domain.model.RefreshToken;
import io.github.krsoliveira.rag.domain.model.Usuario;
import io.github.krsoliveira.rag.domain.port.PasswordHashPort;
import io.github.krsoliveira.rag.domain.port.RefreshTokenRepositoryPort;
import io.github.krsoliveira.rag.domain.port.TokenJwtPort;
import io.github.krsoliveira.rag.domain.port.UsuarioRepositoryPort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AutenticacaoServiceTest {

  private static final Instant INSTANTE_BASE = Instant.parse("2026-12-20T20:00:00.750Z");

  private UsuarioRepoMemoria usuarioRepo;
  private RefreshRepoMemoria refreshRepo;
  private HashFake passwordHash;
  private ClockFixo clock;
  private AutenticacaoService service;

  @BeforeEach
  void setUp() {
    usuarioRepo = new UsuarioRepoMemoria();
    refreshRepo = new RefreshRepoMemoria();
    passwordHash = new HashFake();
    clock = new ClockFixo(INSTANTE_BASE);
    service =
        new AutenticacaoService(usuarioRepo, refreshRepo, passwordHash, new JwtFake(), 3600, clock);
  }

  @Test
  void deveRejeitarSenhaFracaERegistrarEmailDuplicado() {
    assertThatThrownBy(() -> service.registrar("alice@exemplo.test", "Alice", "fraca123"))
        .isInstanceOf(ValidacaoDominioException.class);

    service.registrar("Alice@Exemplo.test", "Alice", "SenhaForte123");

    assertThatThrownBy(() -> service.registrar("alice@exemplo.test", "Alice", "SenhaForte123"))
        .isInstanceOf(ConflitoDominioException.class);
  }

  @Test
  void deveDevolverMesmoErroParaUsuarioDesativadoComSenhaCertaOuErrada() {
    var res = service.registrar("inativa@exemplo.test", "Inativa", "SenhaForte123");
    usuarioRepo.desativar(res.usuario().id());

    assertThatThrownBy(() -> service.autenticar("inativa@exemplo.test", "SenhaForte123"))
        .isInstanceOf(CredenciaisInvalidasException.class)
        .hasMessage(AutenticacaoService.MSG_CREDENCIAIS_INVALIDAS);

    assertThatThrownBy(() -> service.autenticar("inativa@exemplo.test", "OutraSenha999"))
        .isInstanceOf(CredenciaisInvalidasException.class)
        .hasMessage(AutenticacaoService.MSG_CREDENCIAIS_INVALIDAS);
  }

  @Test
  void deveRotacionarRefreshTokenEImpedirReuso() {
    var res = service.registrar("bob@exemplo.test", "Bob", "SenhaForte123");
    String antigo = res.tokens().refreshToken();

    ParTokens novoPar = service.renovar(antigo);

    assertThat(novoPar.refreshToken()).isNotEqualTo(antigo);
    assertThatThrownBy(() -> service.renovar(antigo))
        .isInstanceOf(CredenciaisInvalidasException.class);
  }

  @Test
  void deveTruncarSenhaAlteradaEmESuspenderRefreshTokensAoTrocarSenha() {
    var res = service.registrar("carol@exemplo.test", "Carol", "SenhaForte123");
    String refresh = res.tokens().refreshToken();

    service.alterarSenha(res.usuario().id(), "SenhaForte123", "NovaSenhaForte456");

    Usuario atualizado = usuarioRepo.buscarPorId(res.usuario().id()).orElseThrow();
    assertThat(atualizado.senhaAlteradaEm())
        .isEqualTo(INSTANTE_BASE.truncatedTo(ChronoUnit.SECONDS));
    assertThatThrownBy(() -> service.renovar(refresh))
        .isInstanceOf(CredenciaisInvalidasException.class);
  }

  private static final class HashFake implements PasswordHashPort {
    @Override
    public String hash(String senhaPura) {
      return "h:" + senhaPura;
    }

    @Override
    public boolean confere(String senhaPura, String hash) {
      return hash.equals("h:" + senhaPura);
    }
  }

  private static final class JwtFake implements TokenJwtPort {
    @Override
    public String gerarAccessToken(Usuario usuario, Instant agora) {
      return "jwt-" + usuario.id() + "-" + agora.getEpochSecond();
    }

    @Override
    public Optional<ClaimsToken> validarAccessToken(String token, Instant agora) {
      return Optional.empty();
    }

    @Override
    public long accessTtlSegundos() {
      return 900;
    }
  }

  private static final class UsuarioRepoMemoria implements UsuarioRepositoryPort {
    private final Map<UUID, Usuario> porId = new HashMap<>();

    @Override
    public Usuario salvar(Usuario usuario) {
      porId.put(usuario.id(), usuario);
      return usuario;
    }

    @Override
    public Optional<Usuario> buscarPorEmail(String emailNormalizado) {
      return porId.values().stream().filter(u -> u.email().equals(emailNormalizado)).findFirst();
    }

    @Override
    public Optional<Usuario> buscarPorId(UUID usuarioId) {
      return Optional.ofNullable(porId.get(usuarioId));
    }

    @Override
    public void atualizarSenhaHash(UUID usuarioId, String novoHash, Instant senhaAlteradaEm) {
      Usuario u = porId.get(usuarioId);
      porId.put(
          usuarioId,
          new Usuario(
              u.id(),
              u.email(),
              u.nome(),
              novoHash,
              u.ativo(),
              senhaAlteradaEm,
              u.criadoEm(),
              senhaAlteradaEm));
    }

    void desativar(UUID usuarioId) {
      Usuario u = porId.get(usuarioId);
      porId.put(
          usuarioId,
          new Usuario(
              u.id(),
              u.email(),
              u.nome(),
              u.senhaHash(),
              false,
              u.senhaAlteradaEm(),
              u.criadoEm(),
              u.atualizadoEm()));
    }
  }

  private static final class RefreshRepoMemoria implements RefreshTokenRepositoryPort {
    private final Map<String, RefreshToken> porHash = new HashMap<>();

    @Override
    public void salvar(RefreshToken refreshToken) {
      porHash.put(refreshToken.tokenHash(), refreshToken);
    }

    @Override
    public Optional<RefreshToken> buscarPorHash(String tokenHash) {
      return Optional.ofNullable(porHash.get(tokenHash));
    }

    @Override
    public boolean revogarPorId(UUID tokenId, Instant revogadoEm) {
      var token =
          porHash.values().stream()
              .filter(v -> v.id().equals(tokenId) && v.revogadoEm() == null)
              .findFirst();
      token.ifPresent(v ->
          salvar(
              new RefreshToken(
                  v.id(), v.usuarioId(), v.tokenHash(), v.expiraEm(), revogadoEm, v.criadoEm())));
      return token.isPresent();
    }

    @Override
    public void revogarTodosDoUsuario(UUID usuarioId, Instant revogadoEm) {
      porHash.replaceAll((k, v) ->
          v.usuarioId().equals(usuarioId)
              ? new RefreshToken(
                  v.id(), v.usuarioId(), v.tokenHash(), v.expiraEm(), revogadoEm, v.criadoEm())
              : v);
    }
  }

  private static final class ClockFixo extends Clock {
    private Instant agora;

    private ClockFixo(Instant agora) {
      this.agora = agora;
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return agora;
    }
  }
}
