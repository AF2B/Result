# Single entry point to build and check the library.

SHELL := bash
.SHELLFLAGS := -euo pipefail -c
.DEFAULT_GOAL := help

MVN := mvn --batch-mode --no-transfer-progress

.PHONY: help install build test docs check clean

help: ## list the available commands
	@grep -hE '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-10s %s\n", $$1, $$2}'

install: ## install the library in the local Maven repository
	$(MVN) clean install

build: ## compile; any warning fails
	$(MVN) compile

test: ## run the tests
	$(MVN) test

docs: ## build the Javadoc; any warning fails
	$(MVN) compile javadoc:javadoc

check: ## everything the CI checks
	$(MVN) clean verify javadoc:javadoc

clean: ## remove build output
	$(MVN) clean
