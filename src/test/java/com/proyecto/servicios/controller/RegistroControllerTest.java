package com.proyecto.servicios.controller;

import com.proyecto.servicios.config.GlobalExceptionHandler;
import com.proyecto.servicios.service.RegistroClienteService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RegistroControllerTest {

    private static final String URL = "/api/v1/registro/correo/disponibilidad";

    private MockMvc mockMvc;

    @Mock
    private RegistroClienteService registroClienteService;

    @InjectMocks
    private RegistroController registroController;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(registroController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new MappingJackson2HttpMessageConverter())
                .build();
    }

    @Test
    @DisplayName("Correo ya registrado: disponible=false con mensaje claro y sin datos del cliente existente")
    void correoRegistrado() throws Exception {
        when(registroClienteService.correoDisponible("ana@correo.com")).thenReturn(false);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"correo\":\"ana@correo.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0))
                .andExpect(jsonPath("$.data.disponible").value(false))
                .andExpect(jsonPath("$.mensaje").value("Este correo ya está registrado. Usa otro correo o inicia sesión."))
                // Solo el indicador: ni nombre, ni id, ni ningún otro dato
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    @DisplayName("Correo libre: disponible=true")
    void correoDisponible() throws Exception {
        when(registroClienteService.correoDisponible("nuevo@correo.com")).thenReturn(true);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"correo\":\"nuevo@correo.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.disponible").value(true));
    }

    @Test
    @DisplayName("Formato inválido o vacío: 400 y no se consulta la base de datos")
    void formatoInvalido() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"correo\":\"ana@correo\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"correo\":\"\"}"))
                .andExpect(status().isBadRequest());
        verify(registroClienteService, never()).correoDisponible(anyString());
    }
}
