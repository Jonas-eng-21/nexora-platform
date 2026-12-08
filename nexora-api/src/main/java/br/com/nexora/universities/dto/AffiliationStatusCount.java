package br.com.nexora.universities.dto;

import br.com.nexora.universities.entity.AffiliationStatus;

/** Linha da consulta agregada de vínculos por situação. */
public record AffiliationStatusCount(AffiliationStatus status, long count) {
}
