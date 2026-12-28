import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ApiError, api } from '../services/api';
import type { ChunkResponse, DocumentoResponse, StatusDocumento } from '../types/api';
import { Icon } from './Icon';
import { CATEGORIAS, ROTULOS_CATEGORIA } from '../constants/categorias';

interface DocumentosPanelProps {
  token: string;
}

const ROTULOS_SITUACAO: Record<StatusDocumento, string> = {
  INDEXADO: 'Indexado',
  PROCESSANDO: 'Processando',
  AGUARDANDO: 'Aguardando',
  ERRO: 'Erro',
};

const FORMATADOR_DATA = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

function formatarTamanho(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024)
    return `${(bytes / 1024).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} KB`;
  return `${(bytes / (1024 * 1024)).toLocaleString('pt-BR', { maximumFractionDigits: 2 })} MB`;
}

function classeStatus(status: StatusDocumento): string {
  switch (status) {
    case 'INDEXADO':
      return 'badge-success';
    case 'PROCESSANDO':
    case 'AGUARDANDO':
      return 'badge-warning';
    case 'ERRO':
      return 'badge-error';
  }
}

export function DocumentosPanel({ token }: DocumentosPanelProps) {
  const [documentos, setDocumentos] = useState<DocumentoResponse[]>([]);
  const [total, setTotal] = useState(0);
  const [filtroCategoria, setFiltroCategoria] = useState('');
  const [carregando, setCarregando] = useState(true);
  const [erroLista, setErroLista] = useState<string | null>(null);

  const [arquivo, setArquivo] = useState<File | null>(null);
  const [categoriaUpload, setCategoriaUpload] = useState('estudos');
  const [enviando, setEnviando] = useState(false);
  const [feedback, setFeedback] = useState<{ tipo: 'ok' | 'erro'; texto: string } | null>(null);

  const [docParaExcluir, setDocParaExcluir] = useState<DocumentoResponse | null>(null);
  const [excluindo, setExcluindo] = useState(false);

  const [docSelecionado, setDocSelecionado] = useState<DocumentoResponse | null>(null);
  const [chunks, setChunks] = useState<ChunkResponse[]>([]);
  const [totalChunks, setTotalChunks] = useState(0);
  const [carregandoChunks, setCarregandoChunks] = useState(false);
  const [erroChunks, setErroChunks] = useState<string | null>(null);
  const [arrastando, setArrastando] = useState(false);

  const carregarDocumentos = useCallback(async () => {
    setCarregando(true);
    setErroLista(null);
    try {
      const res = await api.listarDocumentos(token, filtroCategoria, 0, 20);
      setDocumentos(res.itens);
      setTotal(res.total);
    } catch (err) {
      setErroLista(
        err instanceof ApiError ? err.message : 'Não foi possível carregar os documentos.',
      );
    } finally {
      setCarregando(false);
    }
  }, [token, filtroCategoria]);

  useEffect(() => {
    void carregarDocumentos();
  }, [carregarDocumentos]);

  useEffect(() => {
    if (docSelecionado) {
      document
        .getElementById('chunks-heading')
        ?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
    }
  }, [docSelecionado]);

  async function handleUpload(event: FormEvent) {
    event.preventDefault();
    setFeedback(null);
    if (!arquivo) {
      setFeedback({ tipo: 'erro', texto: 'Selecione um arquivo PDF, DOCX, TXT ou MD.' });
      return;
    }

    setEnviando(true);
    try {
      const doc = await api.uploadDocumento(token, arquivo, categoriaUpload);
      setFeedback({
        tipo: 'ok',
        texto: `Documento "${doc.nomeOriginal}" recebido (situação: ${ROTULOS_SITUACAO[doc.status]}).`,
      });
      setArquivo(null);
      const input = document.getElementById('upload-arquivo') as HTMLInputElement | null;
      if (input) input.value = '';
      await carregarDocumentos();
    } catch (err) {
      setFeedback({
        tipo: 'erro',
        texto: err instanceof ApiError ? err.message : 'Falha ao enviar o documento.',
      });
    } finally {
      setEnviando(false);
    }
  }

  async function abrirChunks(doc: DocumentoResponse) {
    setDocSelecionado(doc);
    setCarregandoChunks(true);
    setErroChunks(null);
    try {
      const res = await api.listarChunks(token, doc.id, 0, 20);
      setChunks(res.itens);
      setTotalChunks(res.total);
    } catch (err) {
      setErroChunks(
        err instanceof ApiError ? err.message : 'Não foi possível carregar os trechos.',
      );
    } finally {
      setCarregandoChunks(false);
    }
  }

  async function confirmarExclusao() {
    if (!docParaExcluir) return;
    setExcluindo(true);
    setFeedback(null);
    try {
      await api.removerDocumento(token, docParaExcluir.id);
      if (docSelecionado?.id === docParaExcluir.id) {
        setDocSelecionado(null);
        setChunks([]);
        setTotalChunks(0);
      }
      setFeedback({
        tipo: 'ok',
        texto: `Documento "${docParaExcluir.nomeOriginal}" removido com sucesso.`,
      });
      setDocParaExcluir(null);
      await carregarDocumentos();
    } catch (err) {
      setFeedback({
        tipo: 'erro',
        texto: err instanceof ApiError ? err.message : 'Erro ao remover o documento.',
      });
    } finally {
      setExcluindo(false);
    }
  }

  return (
    <div className="docs-layout">
      <section className="card" aria-labelledby="docs-heading">
        <div className="section-heading">
          <span className="section-icon">
            <Icon name="documents" />
          </span>
          <h2 id="docs-heading" className="card-title">
            Arquivos da biblioteca
          </h2>
        </div>
        <p className="card-subtitle">
          Adicione arquivos à sua base e acompanhe a indexação. Formatos aceitos são PDF, DOCX, TXT
          e MD, até 50 MB.
        </p>

        {feedback && (
          <div
            className={`alert ${feedback.tipo === 'ok' ? 'alert-success' : 'alert-error'}`}
            role="status"
          >
            {feedback.texto}
          </div>
        )}

        <form onSubmit={handleUpload} className="upload-row" noValidate>
          <div
            className={`field upload-file ${arrastando ? 'is-dragging' : ''}`}
            onDragOver={(event) => {
              event.preventDefault();
              setArrastando(true);
            }}
            onDragLeave={() => setArrastando(false)}
            onDrop={(event) => {
              event.preventDefault();
              setArrastando(false);
              const file = event.dataTransfer.files[0];
              if (file) setArquivo(file);
            }}
          >
            <label htmlFor="upload-arquivo">
              <Icon name="plus" /> Selecionar arquivo
            </label>
            <span className="upload-help">
              {arquivo ? arquivo.name : 'Arraste um arquivo ou selecione no computador'}
            </span>
            <input
              id="upload-arquivo"
              className="file-input"
              type="file"
              accept=".pdf,.docx,.txt,.md"
              onChange={(e) => setArquivo(e.target.files?.[0] ?? null)}
            />
          </div>

          <div className="field">
            <label htmlFor="upload-categoria">Categoria</label>
            <select
              id="upload-categoria"
              className="select"
              value={categoriaUpload}
              onChange={(e) => setCategoriaUpload(e.target.value)}
            >
              {CATEGORIAS.map((cat) => (
                <option key={cat} value={cat}>
                  {ROTULOS_CATEGORIA[cat]}
                </option>
              ))}
            </select>
          </div>

          <button type="submit" className="btn btn-primary" disabled={enviando}>
            {enviando ? 'Enviando...' : 'Enviar e indexar'}
          </button>
        </form>

        <div className="filter-row">
          <h3 className="list-heading">Documentos enviados</h3>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <label htmlFor="filtro-cat" className="brand-subtitle" style={{ fontWeight: 600 }}>
              Filtrar categoria:
            </label>
            <select
              id="filtro-cat"
              className="select"
              style={{ width: 'auto' }}
              value={filtroCategoria}
              onChange={(e) => setFiltroCategoria(e.target.value)}
            >
              <option value="">Todas</option>
              {CATEGORIAS.map((cat) => (
                <option key={cat} value={cat}>
                  {ROTULOS_CATEGORIA[cat]}
                </option>
              ))}
            </select>
          </div>
          <span className="brand-subtitle tabular-nums">{total} documento(s)</span>
        </div>

        {docParaExcluir && (
          <div className="confirm-bar" role="alertdialog" aria-label="Confirmar exclusão">
            <span>
              Excluir <strong>{docParaExcluir.nomeOriginal}</strong>? Todos os trechos e vetores
              associados serão removidos permanentemente.
            </span>
            <div style={{ display: 'flex', gap: '8px' }}>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setDocParaExcluir(null)}
                disabled={excluindo}
              >
                Cancelar
              </button>
              <button
                type="button"
                className="btn btn-danger btn-sm"
                onClick={() => void confirmarExclusao()}
                disabled={excluindo}
              >
                {excluindo ? 'Excluindo...' : 'Confirmar exclusão'}
              </button>
            </div>
          </div>
        )}

        {carregando ? (
          <div aria-label="Carregando documentos">
            <div className="skeleton" />
            <div className="skeleton" />
            <div className="skeleton" />
          </div>
        ) : erroLista ? (
          <div className="alert alert-error" role="alert">
            {erroLista}{' '}
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              style={{ marginLeft: '8px' }}
              onClick={() => void carregarDocumentos()}
            >
              Tentar novamente
            </button>
          </div>
        ) : documentos.length === 0 ? (
          <div className="empty-state">
            {filtroCategoria ? (
              <>
                <p>Nenhum documento encontrado para a categoria &ldquo;{filtroCategoria}&rdquo;.</p>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setFiltroCategoria('')}
                >
                  Limpar filtro
                </button>
              </>
            ) : (
              <p>Nenhum documento enviado ainda. Selecione um arquivo acima para começar.</p>
            )}
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Documento</th>
                  <th>Categoria</th>
                  <th className="num">Tamanho</th>
                  <th>Situação</th>
                  <th>Enviado em</th>
                  <th className="num">Ações</th>
                </tr>
              </thead>
              <tbody>
                {documentos.map((doc) => (
                  <tr key={doc.id}>
                    <td>
                      <strong title={doc.nomeOriginal}>{doc.nomeOriginal}</strong>
                      <div className="brand-subtitle">{doc.tipoArquivo}</div>
                    </td>
                    <td>
                      <span className="badge badge-neutral">{doc.categoria}</span>
                    </td>
                    <td className="num">{formatarTamanho(doc.tamanhoBytes)}</td>
                    <td>
                      <span className={`badge ${classeStatus(doc.status)}`}>
                        {ROTULOS_SITUACAO[doc.status]}
                      </span>
                    </td>
                    <td className="tabular-nums">
                      {FORMATADOR_DATA.format(new Date(doc.criadoEm))}
                    </td>
                    <td>
                      <div className="doc-actions">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => void abrirChunks(doc)}
                        >
                          Ver trechos
                        </button>
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          onClick={() => setDocParaExcluir(doc)}
                        >
                          Excluir
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {docSelecionado && (
        <section className="card" aria-labelledby="chunks-heading">
          <h2 id="chunks-heading" className="card-title">
            Trechos do documento
          </h2>
          <p className="card-subtitle">
            {docSelecionado
              ? `${docSelecionado.nomeOriginal} · ${totalChunks} trecho(s) indexado(s)`
              : 'Selecione um documento para consultar seus trechos.'}
          </p>

          {!docSelecionado ? (
            <div className="empty-state">
              <p>Nenhum documento selecionado.</p>
            </div>
          ) : carregandoChunks ? (
            <div>
              <div className="skeleton" />
              <div className="skeleton" />
            </div>
          ) : erroChunks ? (
            <div className="alert alert-error" role="alert">
              {erroChunks}
            </div>
          ) : chunks.length === 0 ? (
            <div className="empty-state">
              <p>Este documento ainda não possui trechos indexados.</p>
            </div>
          ) : (
            <div>
              {chunks.map((chunk) => (
                <article key={chunk.id} className="chunk-card">
                  <div className="chunk-meta">
                    <span className="badge badge-accent tabular-nums">#{chunk.chunkIndex}</span>
                    {chunk.secao && <strong>{chunk.secao}</strong>}
                    {chunk.paginaInicio != null && (
                      <span className="tabular-nums">
                        Pág. {chunk.paginaInicio}
                        {chunk.paginaFim != null && chunk.paginaFim !== chunk.paginaInicio
                          ? `–${chunk.paginaFim}`
                          : ''}
                      </span>
                    )}
                    <span className="tabular-nums">{chunk.tokenCount} unidades de texto</span>
                    <span className="badge badge-neutral mono">
                      Modelo {chunk.embeddingModelVersion}
                    </span>
                  </div>
                  <p className="chunk-body">{chunk.conteudo}</p>
                </article>
              ))}
            </div>
          )}
        </section>
      )}
    </div>
  );
}
