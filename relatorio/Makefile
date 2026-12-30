# A configuração local .latexmkrc é lida automaticamente pelo latexmk.
LATEXMK ?= latexmk
DOCUMENTS := main prepd
PDFS := $(addsuffix .pdf,$(DOCUMENTS))

.PHONY: all $(PDFS) clean clean-all
all: $(PDFS)

# O latexmk verifica as dependências. Cada documento tem os seus auxiliares.
$(PDFS): %.pdf: %.tex
	$(LATEXMK) -pdf -interaction=nonstopmode -halt-on-error -file-line-error -outdir=build/$* $<
	cp build/$*/$@ $@

clean:
	$(LATEXMK) -outdir=build/main -C main.tex
	$(LATEXMK) -outdir=build/prepd -C prepd.tex

clean-all: clean
	$(RM) $(PDFS)
