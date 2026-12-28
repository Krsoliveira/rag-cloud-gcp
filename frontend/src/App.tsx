import { useEffect, useState, type KeyboardEvent } from 'react';
import { AuthView } from './components/AuthView';
import { BuscaHibridaPanel } from './components/BuscaHibridaPanel';
import { ChatPanel } from './components/ChatPanel';
import { DocumentosPanel } from './components/DocumentosPanel';
import { BrandMark, Icon, type IconName } from './components/Icon';
import { useTheme } from './hooks/useTheme';
import { api, SESSION_KEY, SESSION_UPDATED } from './services/api';
import type { AuthResponse } from './types/api';

type Aba = 'chat' | 'documentos' | 'busca';

const SECOES: { id: Aba; nome: string; titulo: string; descricao: string; icon: IconName }[] = [
  {
    id: 'chat',
    nome: 'Conversas',
    titulo: 'Assistente de conhecimento',
    descricao: 'Faça perguntas e explore respostas com fontes dos seus documentos.',
    icon: 'chat',
  },
  {
    id: 'documentos',
    nome: 'Documentos',
    titulo: 'Biblioteca de documentos',
    descricao: 'Organize arquivos, acompanhe a indexação e inspecione os trechos.',
    icon: 'documents',
  },
  {
    id: 'busca',
    nome: 'Busca híbrida',
    titulo: 'Busca híbrida',
    descricao: 'Encontre trechos relevantes e examine os resultados da busca.',
    icon: 'search',
  },
];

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
  const [menuAberto, setMenuAberto] = useState(false);
  const secao = SECOES.find((item) => item.id === aba)!;

  useEffect(() => {
    function onSessionUpdated(event: Event) {
      setSessao((event as CustomEvent<AuthResponse | null>).detail);
    }
    window.addEventListener(SESSION_UPDATED, onSessionUpdated);
    return () => window.removeEventListener(SESSION_UPDATED, onSessionUpdated);
  }, []);

  function handleAuthenticated(auth: AuthResponse) {
    setSessao(auth);
    try {
      sessionStorage.setItem(SESSION_KEY, JSON.stringify(auth));
    } catch {
      // A sessão continua disponível em memória.
    }
  }

  async function handleLogout() {
    const refresh = sessao?.refreshToken;
    setSessao(null);
    setAba('chat');
    setMenuAberto(false);
    try {
      sessionStorage.removeItem(SESSION_KEY);
    } catch {
      // O logout local já foi concluído.
    }
    if (refresh) {
      try {
        await api.logout(refresh);
      } catch {
        // O logout local já foi concluído.
      }
    }
  }

  function navegar(id: Aba) {
    setAba(id);
    setMenuAberto(false);
  }

  function navegarTeclado(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    const direcao =
      event.key === 'ArrowDown' || event.key === 'ArrowRight'
        ? 1
        : event.key === 'ArrowUp' || event.key === 'ArrowLeft'
          ? -1
          : 0;
    if (!direcao) return;
    event.preventDefault();
    const proxima = SECOES[(index + direcao + SECOES.length) % SECOES.length].id;
    navegar(proxima);
    document.getElementById('tab-' + proxima)?.focus();
  }

  if (!sessao) {
    return (
      <AuthView onAuthenticated={handleAuthenticated} theme={theme} onToggleTheme={toggleTheme} />
    );
  }

  return (
    <div className="workspace-shell">
      <aside className={`workspace-sidebar ${menuAberto ? 'is-open' : ''}`}>
        <div className="sidebar-brand">
          <div className="sidebar-logo">
            <BrandMark />
          </div>
          <div className="sidebar-brand-text">
            <strong>RAG Cloud</strong>
            <span>Área de trabalho documental</span>
          </div>
        </div>
        <div className="sidebar-content">
          <div className="sidebar-label">ÁREA DE TRABALHO</div>
          <nav
            className="workspace-nav"
            role="tablist"
            aria-label="Navegação principal"
            aria-orientation="vertical"
          >
            {SECOES.map((item, index) => (
              <button
                key={item.id}
                id={`tab-${item.id}`}
                type="button"
                role="tab"
                aria-selected={aba === item.id}
                aria-controls={`panel-${item.id}`}
                tabIndex={aba === item.id ? 0 : -1}
                className="workspace-nav-item"
                onKeyDown={(event) => navegarTeclado(event, index)}
                onClick={() => navegar(item.id)}
              >
                <Icon name={item.icon} />
                <span>{item.nome}</span>
              </button>
            ))}
          </nav>
          <div className="sidebar-note">
            <Icon name="shield" />
            <div>
              <strong>Área pessoal</strong>
              <span>Seus documentos e conversas</span>
            </div>
          </div>
        </div>
        <div className="sidebar-account">
          <div className="avatar" aria-hidden="true">
            {sessao.usuario.nome.trim().charAt(0).toUpperCase()}
          </div>
          <div className="account-text">
            <strong>{sessao.usuario.nome}</strong>
            <span>{sessao.usuario.email}</span>
          </div>
          <button
            type="button"
            className="sidebar-icon-button"
            onClick={() => void handleLogout()}
            aria-label="Sair da conta"
            title="Sair da conta"
          >
            <Icon name="logout" />
          </button>
        </div>
      </aside>
      <div className="workspace-main">
        <header className="workspace-topbar">
          <button
            type="button"
            className="mobile-menu icon-button"
            aria-label="Alternar menu"
            aria-expanded={menuAberto}
            onClick={() => setMenuAberto(!menuAberto)}
          >
            <Icon name="menu" />
          </button>
          <div className="breadcrumb">
            <span>Área de trabalho</span>
            <span aria-hidden="true">/</span>
            <strong>{secao.nome}</strong>
          </div>
          <button
            type="button"
            className="icon-button theme-button"
            onClick={toggleTheme}
            aria-label="Alternar tema claro e escuro"
            title="Alternar tema"
          >
            <Icon name={theme === 'light' ? 'moon' : 'sun'} />
          </button>
        </header>
        <main className="workspace-content">
          <div className="page-heading">
            <div className="heading-icon">
              <Icon name={secao.icon} />
            </div>
            <div>
              <h1>{secao.titulo}</h1>
              <p>{secao.descricao}</p>
            </div>
          </div>
          <div role="tabpanel" id={`panel-${aba}`} aria-labelledby={`tab-${aba}`}>
            {aba === 'chat' && <ChatPanel token={sessao.accessToken} />}
            {aba === 'documentos' && <DocumentosPanel token={sessao.accessToken} />}
            {aba === 'busca' && <BuscaHibridaPanel token={sessao.accessToken} />}
          </div>
        </main>
      </div>
    </div>
  );
}
