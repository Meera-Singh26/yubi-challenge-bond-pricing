# One command: `make run`  -> compile, run all tests (fail-fast), price sample data, benchmark.
JAVAC ?= javac
JAVA  ?= java
SRC   := $(shell find src -name '*.java')
TST   := $(shell find tests -name '*.java')

.PHONY: run build test bench clean
run: test
	$(JAVA) -cp out/main com.yubi.bond.Main data/sample_bonds.csv 20000

build:
	@mkdir -p out/main out/test
	$(JAVAC) -Xlint:all -d out/main $(SRC)
	$(JAVAC) -Xlint:all -cp out/main -d out/test $(TST)

test: build
	$(JAVA) -cp out/main:out/test com.yubi.bond.TestMain

bench: build
	$(JAVA) -cp out/main com.yubi.bond.Main data/sample_bonds.csv 1000000

clean:
	rm -rf out
