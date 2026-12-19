# Diseño: de una Suite a un ecosistema de aplicaciones

Decidido con Joseba el 19 de diciembre de 2026.

**Para qué.** Que cada persona instale solo las piezas que le interesan y que un agente de IA trabaje con las que haya: buscar un contacto, hacerle una factura y mandársela por correo.

**Opciones.** 8 APK con la gestión junta, o 12 con cada sección por separado. Elegida la segunda. Lo que se pierde, emitir y descontar existencias en una sola operación, se resuelve con entregas pendientes que no se duplican.

## Piezas

Agente (`asistente`) y las once secciones. Paquete `app.suite.<id>`. Windows y Linux siguen siendo un programa con todo dentro: el mismo código, con todas las secciones propias.

## Reglas

1. Cada aplicación guarda **solo sus tablas** y registra solo sus herramientas. `Suite` recibe `secciones` y `vecinos`.
2. Las tablas ajenas se **leen** de su aplicación. Nunca se escriben directamente: se le pide que guarde ella, con sus comprobaciones.
3. Lo que tiene que pasar sí o sí en otra aplicación (descontar existencias al emitir) se anota junto al cambio propio y se entrega después, con una clave que impide repetirlo.
4. Si falta una aplicación, lo demás funciona y se dice qué falta. Un cálculo nunca da cero en silencio.
5. Las aplicaciones solo se contestan si llevan **la misma firma**.
6. La confirmación está en Agente. Lo delicado llega a las demás ya aceptado, y se vuelve a comprobar que el resumen no ha cambiado.
7. Los identificadores llevan una marca propia de cada instalación, para que reinstalar una aplicación no mezcle fichas.
8. Los archivos se nombran `seccion/nombre` y viajan de una aplicación a otra sin pasar por carpetas públicas.
9. Cada aplicación pide solo sus permisos. Las de gestión no tienen ni acceso a internet.
