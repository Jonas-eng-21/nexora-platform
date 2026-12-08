package br.com.nexora.applications.dto;

import br.com.nexora.applications.entity.ApplicationStatus;

/** Linha da consulta agregada de candidaturas por andamento. */
public record ApplicationStatusCount(ApplicationStatus status, long count) {
}
