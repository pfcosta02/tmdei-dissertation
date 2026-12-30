# Compilar com pdfLaTeX e executar Biber sempre que a bibliografia mudar.
$pdf_mode = 1;
$bibtex_use = 2;
@default_files = ('main.tex', 'prepd.tex');

# As siglas são tratadas por makenoidxglossaries no próprio documento.
push @generated_exts, 'glsdefs', 'acn', 'acr', 'alg', 'loa', 'lol';
$clean_ext .= ' %R.ist %R.run.xml %R-blx.bib';
