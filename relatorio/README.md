# Dissertação e relatório de PREPD

Os dois documentos usam a classe `mei-style` do [modelo do MEI do ISEP](https://github.com/MEI-ISEP/master-dissertation-template/tree/7414048bf2f13c071f21eb21b7a231065442b737), com a fonte Latin Modern da dissertação. Cada documento tem um ficheiro principal e pode ser compilado de forma independente.

| Documento | Ficheiro principal | Elementos preliminares |
| --- | --- | --- |
| Dissertação | `main.tex` | Capa de dissertação, declaração de integridade, resumo, abstract em inglês, índices e lista de siglas e acrónimos |
| Relatório de PREPD | `prepd.tex` | Capa da unidade curricular, resumo em português e índices, com paginação de uma face |

## Compilação

Na raiz do repositório, executar `cd relatorio`. Os comandos seguintes usam o Makefile desta pasta.

| Comando | Resultado |
| --- | --- |
| `make prepd.pdf` | Gera apenas `prepd.pdf` |
| `make main.pdf` | Gera apenas `main.pdf` |
| `make` | Gera os dois PDF |
| `make clean` | Limpa os ficheiros de compilação em `build/main/` e `build/prepd/` |
| `make clean-all` | Limpa também as cópias de `main.pdf` e `prepd.pdf` nesta pasta |

O Makefile usa o `latexmk` para repetir as passagens necessárias de pdfLaTeX e Biber. Os ficheiros auxiliares de cada documento ficam separados. Os dois PDF são gerados localmente e estão excluídos do controlo de versões.

No TeXstudio, abrir o ficheiro principal pretendido e escolher **pdfLaTeX** e **Biber**. Para uma compilação manual, executar pdfLaTeX → Biber → pdfLaTeX → pdfLaTeX sobre o mesmo documento. Repetir a última passagem se o LaTeX pedir a atualização dos índices ou das referências. Na primeira compilação depois da mudança de estilo, limpar os auxiliares da versão anterior no editor.

## Dependências

São necessários `make`, `latexmk`, `pdflatex`, `biber` e uma distribuição LaTeX com suporte para português, Latin Modern, KOMA-Script, TikZ, glossaries, xltabular, siunitx, BibLaTeX e **biblatex-ieee**. As siglas são processadas pelo próprio LaTeX.

Em Ubuntu ou Debian, uma instalação típica inclui os seguintes pacotes.

```sh
sudo apt install make latexmk biber lmodern texlive-latex-extra texlive-pictures \
  texlive-science texlive-bibtex-extra texlive-lang-portuguese
```

Para confirmar que o estilo IEEE está instalado, executar `kpsewhich ieee.bbx` e `kpsewhich ieee.cbx`. Cada comando deve indicar o caminho de um ficheiro.

## Onde editar

- `preambulo.tex` contém o título, autor, área, orientação, palavras-chave e a configuração bibliográfica comum.
- `frontmatter/frontmatter.tex` reúne o resumo em português e os índices. A opção `prepd` da classe controla os elementos exclusivos da dissertação, incluindo `frontmatter/abstract.tex` e a lista definida em `frontmatter/glossary.tex`.
- `conteudo.tex` inclui os quatro capítulos em `ch1/` a `ch4/`, a bibliografia e os dois apêndices em `appendices/`. Editar cada capítulo no seu ficheiro original. Para incluir um futuro capítulo só na dissertação, usar `\ifbool{prepd}{}{\input{ch5/chapter5}}` antes de `\printbibliography`.
- `mainbibliography.bib` é a fonte única das referências. O estilo IEEE atribui números pela ordem da primeira citação em cada documento. Usar `\cite{riemann2023}` para uma citação numérica e `\textcite{benjafield2025}` para referir os autores no texto. As citações existentes com `\parencite` e `\parencites` seguem o mesmo formato numérico.
- `extended-abstract/` continua a ser um documento autónomo, com compilação própria.

## Origem do modelo

Adaptação de Nuno Pereira e Paulo Baltarejo (DEI/ISEP), baseada em MastersDoctoralThesis de Vel e Johannes Böttcher. O modelo mantém a licença [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/) e a classe mantém a [LPPL 1.3c](https://www.latex-project.org/lppl/).
