package io.github.krsoliveira.rag.application.service;

import io.github.krsoliveira.rag.domain.exception.ConflitoDominioException;
import io.github.krsoliveira.rag.domain.exception.IngestaoIrrecuperavelException;
import io.github.krsoliveira.rag.domain.exception.RecursoNaoEncontradoException;
import io.github.krsoliveira.rag.domain.exception.ValidacaoDominioException;
import io.github.krsoliveira.rag.domain.model.BlocoExtraido;
import io.github.krsoliveira.rag.domain.model.ChunkTexto;
import io.github.krsoliveira.rag.domain.model.Documento;
import io.github.krsoliveira.rag.domain.model.DocumentoChunk;
import io.github.krsoliveira.rag.domain.model.PaginaResultado;
import io.github.krsoliveira.rag.domain.model.StatusDocumento;
import io.github.krsoliveira.rag.domain.model.UuidV7;
import io.github.krsoliveira.rag.domain.port.DocumentoRepositoryPort;
import io.github.krsoliveira.rag.domain.port.DocumentoStoragePort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort;
import io.github.krsoliveira.rag.domain.port.EmbeddingPort.TipoTarefaEmbedding;
import io.github.krsoliveira.rag.domain.port.ExtratorTextoPort;
import io.github.krsoliveira.rag.domain.port.FilaIngestaoPort;
import io.github.krsoliveira.rag.domain.port.OcrPort;
import io.github.krsoliveira.rag.domain.port.VectorStorePort;
import io.github.krsoliveira.rag.domain.service.ChunkerEstruturado;
import io.github.krsoliveira.rag.domain.service.ContextualizadorTabela;
import io.github.krsoliveira.rag.domain.service.TextoEntrada;
import io.github.krsoliveira.rag.domain.service.ValidadorArquivoUpload;
import io.github.krsoliveira.rag.domain.service.ValidadorArquivoUpload.ArquivoValidado;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class IngestaoDocumentoService {

  private static final int TAMANHO_LOTE_EMBEDDING = 20;
  private static final int TAMANHO_PAGINA_MAXIMO = 50;
  private static final String CATEGORIA_PADRAO = "geral";

  private final ValidadorArquivoUpload validadorArquivo;
  private final ChunkerEstruturado chunker;
  private final DocumentoStoragePort storagePort;
  private final DocumentoRepositoryPort documentoRepository;
  private final FilaIngestaoPort filaIngestaoPort;
  private final ExtratorTextoPort extratorTextoPort;
  private final OcrPort ocrPort;
  private final EmbeddingPort embeddingPort;
  private final VectorStorePort vectorStorePort;
  private final Clock clock;

  public IngestaoDocumentoService(
      ValidadorArquivoUpload validadorArquivo,
      ChunkerEstruturado chunker,
      DocumentoStoragePort storagePort,
      DocumentoRepositoryPort documentoRepository,
      FilaIngestaoPort filaIngestaoPort,
      ExtratorTextoPort extratorTextoPort,
      OcrPort ocrPort,
      EmbeddingPort embeddingPort,
      VectorStorePort vectorStorePort,
      Clock clock) {
    this.validadorArquivo = validadorArquivo;
    this.chunker = chunker;
    this.storagePort = storagePort;
    this.documentoRepository = documentoRepository;
    this.filaIngestaoPort = filaIngestaoPort;
    this.extratorTextoPort = extratorTextoPort;
    this.ocrPort = ocrPort;
    this.embeddingPort = embeddingPort;
    this.vectorStorePort = vectorStorePort;
    this.clock = clock;
  }

  public Documento registrarUpload(
      UUID usuarioId, String nomeOriginal, String contentType, String categoria, byte[] bytes) {
    if (usuarioId == null) {
      throw new ValidacaoDominioException("usuario_id_obrigatorio", "ID do usuário é obrigatório.");
    }

    ArquivoValidado validado = validadorArquivo.validarESanitizar(nomeOriginal, contentType, bytes);
    if (documentoRepository.buscarPorSha256EUsuario(validado.sha256(), usuarioId).isPresent()) {
      throw new ConflitoDominioException(
          "documento_duplicado", "Este documento já foi enviado anteriormente.");
    }

    UUID documentoId = UuidV7.gerar();
    String categoriaNormalizada = normalizarCategoria(categoria);
    String storageUri =
        storagePort.salvar(
            usuarioId, documentoId, validado.nomeSanitizado(), bytes, validado.contentTypeSeguro());

    Instant agora = clock.instant();
    Documento documento =
        new Documento(
            documentoId,
            usuarioId,
            validado.nomeSanitizado(),
            categoriaNormalizada,
            validado.tipo(),
            validado.tamanhoBytes(),
            validado.sha256(),
            storageUri,
            StatusDocumento.AGUARDANDO,
            null,
            1,
            agora,
            agora);

    Documento salvo = documentoRepository.salvar(documento);
    String chaveIdempotencia = salvo.id() + ":" + salvo.versao();
    filaIngestaoPort.enfileirarIngestao(usuarioId, salvo.id(), salvo.versao(), chaveIdempotencia);
    return documentoRepository.buscarPorIdEUsuario(salvo.id(), usuarioId).orElse(salvo);
  }

  public void processarIngestao(UUID usuarioId, UUID documentoId, int versao) {
    Documento doc =
        documentoRepository
            .buscarPorIdEUsuario(documentoId, usuarioId)
            .orElseThrow(() ->
                new RecursoNaoEncontradoException(
                    "documento_nao_encontrado", "Documento não encontrado."));

    // Consumo idempotente: se já indexado nessa versão, não reprocessa.
    if (doc.status() == StatusDocumento.INDEXADO && doc.versao() == versao) {
      return;
    }

    documentoRepository.atualizarStatus(usuarioId, documentoId, StatusDocumento.PROCESSANDO, null);

    try {
      byte[] conteudo = storagePort.baixar(usuarioId, doc.storageUri());
      List<BlocoExtraido> blocos = extratorTextoPort.extrair(doc.tipoArquivo(), conteudo, ocrPort);
      List<ChunkTexto> chunksTexto = chunker.segmentar(blocos);

      if (chunksTexto.isEmpty()) {
        documentoRepository.atualizarStatus(
            usuarioId,
            documentoId,
            StatusDocumento.ERRO,
            "Nenhum texto extraível encontrado no documento.");
        throw new IngestaoIrrecuperavelException(
            "sem_texto_extraivel", "Nenhum texto extraível encontrado no documento.");
      }

      List<DocumentoChunk> chunks = gerarChunksComEmbeddings(doc, chunksTexto);
      vectorStorePort.substituirChunksDoDocumento(usuarioId, documentoId, chunks);
      documentoRepository.atualizarStatus(usuarioId, documentoId, StatusDocumento.INDEXADO, null);
    } catch (IngestaoIrrecuperavelException ex) {
      throw ex;
    } catch (ValidacaoDominioException ex) {
      documentoRepository.atualizarStatus(
          usuarioId, documentoId, StatusDocumento.ERRO, ex.getMessage());
      throw new IngestaoIrrecuperavelException(ex.getCodigo(), ex.getMessage());
    } catch (RuntimeException ex) {
      documentoRepository.atualizarStatus(
          usuarioId,
          documentoId,
          StatusDocumento.ERRO,
          "Falha temporária no processamento. Tente novamente.");
      throw ex;
    }
  }

  public PaginaResultado<Documento> listarDocumentos(
      UUID usuarioId, String categoria, int pagina, int tamanho) {
    TextoEntrada.validar(categoria);
    int paginaSegura = Math.max(0, pagina);
    int tamanhoSeguro = limitarTamanhoPagina(tamanho);
    String cat = (categoria == null || categoria.isBlank()) ? null : categoria.trim();
    return documentoRepository.listarPorUsuarioPaginado(
        usuarioId, cat, paginaSegura, tamanhoSeguro);
  }

  public Documento obterDocumento(UUID usuarioId, UUID documentoId) {
    return documentoRepository
        .buscarPorIdEUsuario(documentoId, usuarioId)
        .orElseThrow(() ->
            new RecursoNaoEncontradoException(
                "documento_nao_encontrado", "Documento não encontrado."));
  }

  public PaginaResultado<DocumentoChunk> listarChunks(
      UUID usuarioId, UUID documentoId, int pagina, int tamanho) {
    obterDocumento(usuarioId, documentoId);
    return documentoRepository.listarChunksPorDocumentoEUsuario(
        usuarioId, documentoId, Math.max(0, pagina), limitarTamanhoPagina(tamanho));
  }

  public void removerDocumento(UUID usuarioId, UUID documentoId) {
    Documento doc = obterDocumento(usuarioId, documentoId);
    storagePort.removerSeExistir(usuarioId, doc.storageUri());
    documentoRepository.removerPorIdEUsuario(usuarioId, documentoId);
  }

  private List<DocumentoChunk> gerarChunksComEmbeddings(
      Documento doc, List<ChunkTexto> chunksTexto) {
    List<DocumentoChunk> resultado = new ArrayList<>(chunksTexto.size());
    String versaoModelo = embeddingPort.versaoModelo();
    int dimEsperada = embeddingPort.dimensao();

    for (int inicio = 0; inicio < chunksTexto.size(); inicio += TAMANHO_LOTE_EMBEDDING) {
      int fim = Math.min(inicio + TAMANHO_LOTE_EMBEDDING, chunksTexto.size());
      List<ChunkTexto> lote = chunksTexto.subList(inicio, fim);
      List<String> textos = lote.stream().map(this::montarTextoParaEmbedding).toList();
      List<float[]> vetores =
          embeddingPort.gerarEmbeddings(textos, TipoTarefaEmbedding.RETRIEVAL_DOCUMENT);

      if (vetores == null || vetores.size() != lote.size()) {
        throw new IllegalStateException(
            "Quantidade de embeddings retornada diverge do tamanho do lote.");
      }

      for (int i = 0; i < lote.size(); i++) {
        float[] vetor = vetores.get(i);
        if (vetor == null || vetor.length != dimEsperada) {
          throw new IllegalStateException("Dimensão de embedding divergente da configurada.");
        }
        ChunkTexto ct = lote.get(i);
        resultado.add(
            new DocumentoChunk(
                UuidV7.gerar(),
                doc.id(),
                doc.usuarioId(),
                doc.categoria(),
                ct.chunkIndex(),
                ct.paginaInicio(),
                ct.paginaFim(),
                ct.secao(),
                ct.conteudo(),
                ct.conteudoHash(),
                ct.tokenCount(),
                vetor,
                versaoModelo));
      }
    }
    return resultado;
  }

  private String montarTextoParaEmbedding(ChunkTexto chunk) {
    String conteudo = ContextualizadorTabela.enriquecer(chunk.conteudo());
    if (chunk.secao() == null || chunk.secao().isBlank()) {
      return conteudo;
    }
    return chunk.secao() + "\n" + conteudo;
  }

  private String normalizarCategoria(String categoria) {
    if (categoria == null || categoria.isBlank()) {
      return CATEGORIA_PADRAO;
    }
    String limpa = categoria.trim().toLowerCase(java.util.Locale.ROOT);
    return limpa.length() > 64 ? limpa.substring(0, 64) : limpa;
  }

  private int limitarTamanhoPagina(int tamanho) {
    if (tamanho <= 0) {
      return 20;
    }
    return Math.min(tamanho, TAMANHO_PAGINA_MAXIMO);
  }
}
