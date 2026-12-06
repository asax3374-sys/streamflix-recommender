# STREAMFLIX — Sistema de recomendación inteligente en Java

Aplicación web local para el caso práctico StreamFlix del curso **Artificial Intelligence with Machine Learning in Java**. El servidor, la lógica de negocio y los algoritmos están implementados en Java; la interfaz se abre en el navegador.

## 1. Requisitos

- Java 8 o superior para ejecutar la aplicación. El proyecto incluye clases precompiladas compatibles con Java 8; para recompilar o modificar el código se recomienda instalar un JDK (comando `javac -version`).
- Windows 10/11, Linux o macOS.
- Navegador moderno.
- No requiere MySQL, internet, Maven ni dependencias externas.

> Importante: el paquete incluye el programa ya compilado para Java 8. Por eso puedes ejecutarlo con Java Runtime si no tienes `javac`. Para modificar el código o volver a compilarlo sí necesitas un JDK.

## 2. Inicio en Windows

1. Descomprime la carpeta `StreamFlix_Recommender`.
2. Entra a la carpeta.
3. Haz doble clic en `run.bat`.
4. Espera el mensaje `StreamFlix iniciado en http://localhost:8080`.
5. Abre `http://localhost:8080` en Chrome, Edge o Firefox.
6. Para apagar el servidor vuelve a la ventana negra y presiona `CTRL + C`.

El archivo `run.bat` compila automáticamente si detecta `javac`; si no, usa las clases precompiladas de `out/`. Si el puerto 8080 ya está ocupado, modifica `set STREAMFLIX_PORT=8080` en `run.bat` por otro puerto libre, por ejemplo 8091.

## 3. Inicio en Linux o macOS

En una terminal, dentro de la carpeta del proyecto:

```bash
chmod +x run.sh
./run.sh
```

Luego abre `http://localhost:8080`.

## 4. Cuentas de demostración

| Rol | Usuario | Contraseña |
|---|---|---|
| Administrador | `admin` | `streamflix2026` |
| Usuario | `ana` | `demo123` |
| Usuario | `carlos` | `demo123` |
| Usuario | `lucia` | `demo123` |
| Usuario | `diego` | `demo123` |

Las cuentas y películas iniciales son datos ficticios creados para demostrar el funcionamiento del algoritmo. Cambia las contraseñas y añade controles antes de cualquier uso real.

**Despliegue en Render:** el usuario administrador sigue llamándose `admin`, pero la contraseña del servicio publicado se obtiene de la variable privada `STREAMFLIX_ADMIN_PASSWORD` configurada en Render. La contraseña local `streamflix2026` queda únicamente como valor predeterminado para la ejecución local cuando no se define esa variable.

## 5. Funcionalidades incluidas

### Usuario

- Inicio y cierre de sesión.
- Catálogo con búsqueda por nombre y género.
- Calificación de películas de 1 a 5 estrellas.
- Registro de películas vistas e historial.
- Recomendaciones personalizadas con explicación del motivo.
- Indicadores del perfil: películas calificadas, vistas y promedio personal.

### Administrador

- Panel con indicadores de usuarios, películas, calificaciones y visualizaciones.
- CRUD de películas: crear, editar y eliminar.
- CRUD básico de usuarios: crear, editar y eliminar cuentas de usuario.
- Vista de información del clasificador ID3 y validación cruzada.

### Inteligencia Artificial / Machine Learning

1. **Filtrado colaborativo:** calcula similitud de Pearson sobre películas calificadas en común y usa valoraciones de usuarios similares.
2. **Análisis de contenido:** calcula afinidad de géneros según las calificaciones históricas del usuario.
3. **Árbol ID3:** clasifica preferencias `LIKE` y `DISLIKE` usando género principal, época y duración. `LIKE` corresponde a notas 4–5; `DISLIKE` a notas 1–3.
4. **Entropía y ganancia de información:** el árbol selecciona el atributo con mayor reducción de entropía.
5. **Modelo híbrido:** combina filtrado colaborativo (50 %), contenido (30 %) e ID3 (20 %) cuando existe información colaborativa. Cuando no existe, redistribuye los pesos hacia contenido, popularidad e ID3.
6. **Validación cruzada:** la pantalla de administración muestra una validación de cinco particiones (5-fold) del clasificador ID3.
7. **Comparación de ranking:** el sistema reserva aproximadamente 20 % de valoraciones por usuario (holdout) y calcula Precision@5 y Recall@5 para comparar un ranking básico por popularidad con el recomendador híbrido. Es una evaluación offline de demostración, no una prueba A/B.

## 6. Persistencia de datos

La primera ejecución crea automáticamente:

- `data/users.csv`
- `data/movies.csv`
- `data/ratings.csv`
- `data/history.csv`

Los campos se codifican en Base64 para proteger separadores y conservar tildes. Las modificaciones se guardan en esos archivos y permanecen al reiniciar el programa. Para restaurar los datos de demostración, detén el servidor, elimina esos cuatro CSV y vuelve a ejecutar el sistema.

## 7. Estructura del proyecto

```text
StreamFlix_Recommender/
├── src/streamflix/
│   ├── Main.java             # Servidor HTTP, API y sesiones
│   ├── Models.java           # Usuario, película, calificación e historial
│   ├── DataStore.java        # Datos iniciales y persistencia local
│   ├── Recommender.java      # Filtrado colaborativo, contenido e híbrido
│   ├── DecisionTreeID3.java  # Entropía, ganancia, ID3 y validación
│   ├── RecommendationEvaluator.java # Precision@K y Recall@K offline
│   └── Json.java             # Serialización JSON
├── public/
│   ├── index.html            # Interfaz
│   ├── styles.css            # Diseño adaptable
│   └── app.js                # Interacción con la API
├── data/                     # CSV persistentes (se generan al ejecutar)
├── run.bat                   # Compilar y ejecutar en Windows
├── run.sh                    # Compilar y ejecutar en Linux/macOS
└── README.md
```

## 8. Flujo de funcionamiento

```text
Usuario inicia sesión
        ↓
Consulta catálogo y registra calificaciones / visualizaciones
        ↓
Java recupera historial y valoraciones
        ↓
┌──────────────────┬──────────────────┬────────────────┐
│ Filtrado         │ Análisis de      │ Árbol ID3      │
│ colaborativo     │ contenido        │ Entropía/Gan.  │
└────────┬─────────┴────────┬─────────┴───────┬────────┘
         └──────────────────┼─────────────────┘
                            ↓
                 Motor híbrido de ranking
                            ↓
              Lista de recomendaciones explicadas
```

## 9. Endpoints principales

| Método | Ruta | Uso |
|---|---|---|
| POST | `/api/login` | Inicio de sesión |
| GET | `/api/movies` | Catálogo |
| GET | `/api/recommendations` | Recomendaciones del usuario autenticado |
| POST | `/api/ratings` | Guardar una calificación |
| POST | `/api/watch` | Registrar visualización |
| GET | `/api/history` | Historial personal |
| GET | `/api/insights` | Métricas del ID3 (administrador) |
| POST | `/api/admin/movies/save` | Crear/editar película |
| POST | `/api/admin/movies/delete` | Eliminar película |
| GET | `/api/admin/users` | Listar usuarios (administrador) |

## 10. Alcance y limitaciones importantes

- Es un prototipo académico ejecutado localmente, no una plataforma de streaming comercial.
- No reproduce películas ni integra proveedores de contenido.
- Los datos iniciales son ficticios. La precisión, la validación cruzada y la comparación de ranking son resultados del conjunto de demostración y **no deben presentarse como métricas reales de StreamFlix**.
- La opción “Ver” registra una visualización manual, pero no hay reproductor de vídeo ni se mide duración real de reproducción. Para comparar tiempo de visualización sería necesaria una integración de reproducción y eventos de inicio, pausa y fin.
- El clasificador ID3 utiliza atributos categóricos simples y pocas características para explicar el aprendizaje en el curso.
- La autenticación y el almacenamiento se diseñaron para demostración local. Antes de publicar en internet se requiere HTTPS, almacenamiento seguro de contraseñas con un algoritmo especializado (por ejemplo, Argon2/bcrypt), protección CSRF, límites de intentos, gestión robusta de sesiones, validación adicional y una base de datos transaccional.
- La similitud de Pearson necesita al menos dos películas calificadas en común; si no hay suficientes datos, el sistema usa contenido, ID3 y popularidad como respaldo.

## 11. Comprobación manual

1. Inicia sesión como `ana`.
2. Entra en **Para ti** y revisa la lista recomendada.
3. En **Explorar catálogo**, califica una película y marca otra como vista.
4. Regresa a **Para ti** y confirma que las recomendaciones se recalculan.
5. Cierra sesión e ingresa como `admin`.
6. En **Panel administrativo**, agrega una película y crea un usuario.
7. En **Modelo de IA (ID3)** consulta el atributo raíz, entropía, ganancia, validación cruzada y comparación Precision@5 / Recall@5.
8. Detén y vuelve a iniciar la aplicación; verifica que las modificaciones permanezcan guardadas.

---

**Proyecto didáctico para SENATI.** La implementación en Java demuestra los conceptos solicitados en el caso práctico; para un despliegue real se necesitarían pruebas con usuarios reales, un conjunto de datos mayor, evaluación temporal y controles de seguridad de producción.
