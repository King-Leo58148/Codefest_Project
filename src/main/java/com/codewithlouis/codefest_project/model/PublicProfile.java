package com.codewithlouis.codefest_project.model;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A user as any signed-in visitor may see them. "username" is the email, so it is hidden too. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@JacksonAnnotationsInside
@JsonIgnoreProperties({"email", "username", "ghanaCardNumber", "ghanaCardStatus", "momoNumber", "authorities", "suspended", "emailVerified"})
public @interface PublicProfile {
}
