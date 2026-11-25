package pe.devfest.scam.core.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.inject.Qualifier;

/**
 * Gemma (Ollama) con {@code think=false} para el investigador: decide herramientas y resume. Gemma 4 piensa por defecto y en CPU
 * eso multiplica la latencia de cada paso sin cambiar el resultado.
 */
@Qualifier
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
public @interface FastModel {
}
