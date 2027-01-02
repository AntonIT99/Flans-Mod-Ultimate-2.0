package com.flansmodultimate.client.model;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a helper of a model class that only drawing code calls, though its signature does not show it. A change of it
 * moves no muzzle, so it does not make the stored muzzle measurements outdated. Code that a model may run while it is
 * built must not carry it.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface DrawingOnly
{}
