package com.codewithlouis.codefest_project.model;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A user as the other side of a bid or deal may see them: contactable, but no ID numbers. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@JacksonAnnotationsInside
@JsonIgnoreProperties({"ghanaCardNumber", "ghanaCardStatus", "momoNumber"})
public @interface CounterpartyProfile {
}
