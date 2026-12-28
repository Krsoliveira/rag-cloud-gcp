import { render, screen } from '@testing-library/react';
import { TextoComTabelas } from '../components/TextoComTabelas';

it('apresenta tabelas com cabeçalhos acessíveis e texto ao redor', () => {
  render(
    <TextoComTabelas
      texto={'Receitas\n| Ano | Receita |\n| --- | --- |\n| 2024 | 100 |\nConclusão'}
    />,
  );
  expect(screen.getByRole('columnheader', { name: 'Receita' })).toBeInTheDocument();
  expect(screen.getByRole('cell', { name: '2024' })).toBeInTheDocument();
  expect(screen.getByText('Conclusão')).toBeInTheDocument();
});

it('mantém conteúdo HTML como texto', () => {
  render(<TextoComTabelas texto={'<script>alert(1)</script>'} />);
  expect(screen.getByText('<script>alert(1)</script>')).toBeInTheDocument();
});
