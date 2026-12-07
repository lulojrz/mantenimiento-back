package com.mantenimiento.DTO;

import com.mantenimiento.model.enums.RolUsuario;

public class UsuarioDTO {

    private String nombre;
    private String apellido;
    private String email;
    private String password;
    private RolUsuario rol;
    private Long congregacionId;
    private String aliasHabitual;
    private String telefono;
    private Boolean activo;

    public UsuarioDTO() {
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getApellido() {
        return apellido;
    }

    public void setApellido(String apellido) {
        this.apellido = apellido;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public RolUsuario getRol() {
        return rol;
    }

    public void setRol(RolUsuario rol) {
        this.rol = rol;
    }

    public Long getCongregacionId() {
        return congregacionId;
    }

    public void setCongregacionId(Long congregacionId) {
        this.congregacionId = congregacionId;
    }

    public String getAliasHabitual() {
        return aliasHabitual;
    }

    public void setAliasHabitual(String aliasHabitual) {
        this.aliasHabitual = aliasHabitual;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public Boolean getActivo() {
        return activo;
    }

    public void setActivo(Boolean activo) {
        this.activo = activo;
    }
}