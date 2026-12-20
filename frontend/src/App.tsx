import { useState } from 'react';
import { AuthView } from './components/AuthView';
import { BuscaHibridaPanel } from './components/BuscaHibridaPanel';
import { ChatPanel } from './components/ChatPanel';
import { DocumentosPanel } from './components/DocumentosPanel';
import { useTheme } from './hooks/useTheme';
import { api } from './services/api';
import type { AuthResponse } from './types/api';

type Aba = 'chat' | 'documentos' | 'busca';

const SESSION_KEY = 'rag-cloud-session';

function carregarSessao(): AuthResponse | null {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY);
    return raw ? (JSON.parse(raw) as AuthResponse) : null;
  } catch {
    return null;
  }
}

export function App() {
  const { theme, toggleTheme } = useTheme();
  const [sessao, setSessao] = useState<AuthResponse | null>(carregarSessao);
  const [aba, setAba] = useState<Aba>('chat');

  function handleAuthenticated(auth: AuthResponse) {
    setSessao(auth);
    try {
      sessionStorage.setItem(SESSION_KEY, JSON.stringify(auth));
    } catch {
      // Ignora falha de armazenamento da sessão.
    }
  }

  async function handleLogout() {
    const refresh = sessao?.refreshToken;
    setSessao(null);
    setAba('chat');
    try {
      sessionStorage.removeItem(SESSION_KEY);
    } catch {
      // Ignora falha de armazenamento da sessão.
    }
    if (refresh) {
      try {
        await api.logout(refresh);
      } catch {
        // Logout local já foi concluído.
      }
    }
  }

  if (!sessao) {
    return (
      <AuthView onAuthenticated={handleAuthenticated} theme={theme} onToggleTheme={toggleTheme} />
    );
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand">
          <div className="brand-mark" aria-hidden="true">
            RG
          </div>
          <div>
            <div className="brand-title">RAG Cloud GCP</div>
            <div className="brand-subtitle">pgvector · Vertex AI · Document AI</div>
          </div>
        </div>

        <nav className="nav-tabs" role="tablist" aria-label="Navegação principal">
          <button
            type="button"
            role="tab"
            aria-selected={aba === 'chat'}
            className="nav-tab"
            onClick={() => setAba('chat')}
          >
            Chat
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={aba === 'documentos'}
            className="nav-tab"
            onClick={() => setAba('documentos')}
          >
            Documentos e chunks
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={aba === 'busca'}
            className="nav-tab"
            onClick={() => setAba('busca')}
          >
            Busca híbrida
          </button>
        </nav>

        <div className="topbar-actions">
          <span className="user-pill" title={sessao.usuario.email}>
            {sessao.usuario.nome}
          </span>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={toggleTheme}
            aria-label="Alternar tema claro e escuro"
          >
            {theme === 'light' ? 'Escuro' : 'Claro'}
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => void handleLogout()}
          >
            Sair
          </button>
        </div>
      </header>

      <main className="main-container">
        {aba === 'chat' && <ChatPanel token={sessao.accessToken} />}
        {aba === 'documentos' && <DocumentosPanel token={sessao.accessToken} />}
        {aba === 'busca' && <BuscaHibridaPanel token={sessao.accessToken} />}
      </main>
    </div>
  );
}
