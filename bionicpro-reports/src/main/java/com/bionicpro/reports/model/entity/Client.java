package com.bionicpro.reports.model.entity;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
public class Client {

    private Integer userId;

    private String userName;

    private String email;

    private Integer age;

    private String prosthesisType;

    private LocalDate registrationDate;

    private LocalDateTime createdAt;
}