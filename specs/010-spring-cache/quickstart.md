# Quickstart: validar caché de catálogo

```powershell
.\gradlew.bat --no-daemon compileJava compileTestJava --console=plain
```

Luego, en pruebas de integración, verificar una repetición de consulta, una clave distinta por filtros/paginación, invalidación posterior al commit, ausencia de invalidación ante rollback y limpieza después de revaluación parcial. La caché es local a cada proceso.
