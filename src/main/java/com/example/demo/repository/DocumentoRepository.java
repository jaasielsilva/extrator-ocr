package com.example.demo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.example.demo.model.Documento;

public interface DocumentoRepository extends JpaRepository<Documento, Long> {
}