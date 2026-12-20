import { useState, type FormEvent } from 'react';
import { ApiError, api } from '../services/api';
import type { AuthResponse } from '../types/api';

interface AuthViewProps {
  onAuthenticated: (auth: AuthResponse) => void;
  theme: 'light' | 'dark';
  onToggleTheme: () => void;
}

export function AuthView({ onAuthenticated, theme, onToggleTheme }: AuthViewProps) {
  const [modo, setModo] = useState<'login' | 'registrar'>('login');
  const [nome, setNome] = useState('');
  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setErro(null);

    if (!email.trim() || !senha) {
      setErro('Informe seu e-mail e senha.');
      return;
    }
    if (modo === 'registrar') {
      if (!nome.trim()) {
        setErro('Informe seu nome.');
        return;
      }
      if (senha.length < 10) {
        setErro('A senha deve ter ao menos 10 caracteres (maiúscula, minúscula e dígito).');
        return;
      }
    }

    setEnviando(true);
    try {
      const auth =
        modo === 'login'
          ? await api.login({ email: email.trim(), senha })
          : await api.registrar({ email: email.trim(), nome: nome.trim(), senha });
      onAuthenticated(auth);
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 429 && err.retryAfter) {
          setErro(`${err.message} (Tente novamente em ${err.retryAfter} s.)`);
        } else {
          setErro(err.message);
        }
      } else {
        setErro('Não foi possível conectar ao servidor. Tente novamente.');
      }
    } finally {
      setEnviando(false);
    }
  }

  return (
    <main className="auth-page">
      <section className="card auth-card" aria-labelledby="auth-heading">
        <div className="auth-header">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <div className="brand">
              <div className="brand-mark" aria-hidden="true">
                RG
              </div>
              <div>
                <h1 id="auth-heading" className="brand-title" style={{ margin: 0 }}>
                  RAG Cloud GCP
                </h1>
                <div className="brand-subtitle">Busca híbrida (pgvector) e chat fundamentado</div>
              </div>
            </div>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={onToggleTheme}
              aria-label="Alternar tema claro e escuro"
            >
              {theme === 'light' ? 'Escuro' : 'Claro'}
            </button>
          </div>
        </div>

        <div className="nav-tabs auth-tabs" role="tablist" aria-label="Modo de autenticação">
          <button
            type="button"
            role="tab"
            aria-selected={modo === 'login'}
            className="nav-tab"
            onClick={() => {
              setModo('login');
              setErro(null);
            }}
          >
            Entrar
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={modo === 'registrar'}
            className="nav-tab"
            onClick={() => {
              setModo('registrar');
              setErro(null);
            }}
          >
            Criar conta
          </button>
        </div>

        {erro && (
          <div className="alert alert-error" role="alert">
            {erro}
          </div>
        )}

        <form className="auth-form" onSubmit={handleSubmit} noValidate>
          {modo === 'registrar' && (
            <div className="field">
              <label htmlFor="auth-nome">Nome completo</label>
              <input
                id="auth-nome"
                className="input"
                type="text"
                autoComplete="name"
                value={nome}
                onChange={(e) => setNome(e.target.value)}
                required
              />
            </div>
          )}

          <div className="field">
            <label htmlFor="auth-email">E-mail</label>
            <input
              id="auth-email"
              className="input"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
          </div>

          <div className="field">
            <label htmlFor="auth-senha">Senha</label>
            <input
              id="auth-senha"
              className="input"
              type="password"
              autoComplete={modo === 'login' ? 'current-password' : 'new-password'}
              value={senha}
              onChange={(e) => setSenha(e.target.value)}
              required
            />
            {modo === 'registrar' && (
              <span className="brand-subtitle">
                Mínimo 10 caracteres com letra maiúscula, minúscula e número.
              </span>
            )}
          </div>

          <button type="submit" className="btn btn-primary" disabled={enviando}>
            {enviando
              ? modo === 'login'
                ? 'Entrando...'
                : 'Criando conta...'
              : modo === 'login'
                ? 'Entrar na plataforma'
                : 'Criar minha conta'}
          </button>
        </form>
      </section>
    </main>
  );
}
