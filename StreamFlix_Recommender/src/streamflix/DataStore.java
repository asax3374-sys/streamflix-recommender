package streamflix;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import streamflix.Models.Movie;
import streamflix.Models.Rating;
import streamflix.Models.User;
import streamflix.Models.Watch;

/** Local file persistence for the educational demo. Each field is Base64 encoded to keep delimiters safe. */
class DataStore {
    final List<User> users = new ArrayList<User>();
    final List<Movie> movies = new ArrayList<Movie>();
    final List<Rating> ratings = new ArrayList<Rating>();
    final List<Watch> watches = new ArrayList<Watch>();
    private final Path dataDir;

    DataStore() throws IOException {
        this.dataDir = Paths.get("data").toAbsolutePath().normalize();
        Files.createDirectories(dataDir);
        loadOrSeed();
    }

    synchronized void loadOrSeed() throws IOException {
        Path u=dataDir.resolve("users.csv"), m=dataDir.resolve("movies.csv"), r=dataDir.resolve("ratings.csv"), w=dataDir.resolve("history.csv");
        if (Files.exists(u) && Files.exists(m) && Files.exists(r) && Files.exists(w)) {
            loadUsers(u); loadMovies(m); loadRatings(r); loadWatches(w);
        } else {
            seed(); saveAll();
        }
        if (users.isEmpty() || movies.isEmpty()) {
            users.clear(); movies.clear(); ratings.clear(); watches.clear(); seed(); saveAll();
        }
    }

    private void seed() {
        String adminPassword = System.getenv("STREAMFLIX_ADMIN_PASSWORD");
        if (adminPassword == null || adminPassword.trim().isEmpty()) {
            adminPassword = "streamflix2026"; // Local demo fallback; Render overrides this with a private environment variable.
        }
        users.add(new User("U001", "Administrador StreamFlix", "admin", hash("U001", adminPassword), "ADMIN"));
        users.add(new User("U002", "Ana Torres", "ana", hash("U002", "demo123"), "USER"));
        users.add(new User("U003", "Carlos Ruiz", "carlos", hash("U003", "demo123"), "USER"));
        users.add(new User("U004", "Lucía Mendoza", "lucia", hash("U004", "demo123"), "USER"));
        users.add(new User("U005", "Diego Salas", "diego", hash("U005", "demo123"), "USER"));

        movies.add(new Movie("M001","Origen","Ciencia ficción,Acción,Misterio",2010,148,"Un especialista descubre que puede entrar en los sueños y plantar una idea en la mente de otra persona."));
        movies.add(new Movie("M002","Interestelar","Ciencia ficción,Drama,Aventura",2014,169,"Un grupo de exploradores viaja más allá de la galaxia para buscar un futuro para la humanidad."));
        movies.add(new Movie("M003","El viaje de Chihiro","Animación,Fantasía,Aventura",2001,125,"Una niña descubre un mundo mágico mientras intenta rescatar a sus padres."));
        movies.add(new Movie("M004","Parásitos","Drama,Suspenso",2019,132,"Dos familias de realidades opuestas cruzan sus caminos en una historia de tensión social."));
        movies.add(new Movie("M005","Mad Max: Furia en el camino","Acción,Aventura",2015,120,"En un desierto postapocalíptico, un grupo lucha por escapar de un tirano."));
        movies.add(new Movie("M006","Coco","Animación,Familia,Fantasía",2017,105,"Un niño músico viaja al mundo de los muertos para descubrir la historia de su familia."));
        movies.add(new Movie("M007","La llegada","Ciencia ficción,Drama,Misterio",2016,116,"Una lingüista intenta comunicarse con visitantes extraterrestres."));
        movies.add(new Movie("M008","John Wick","Acción,Crimen,Suspenso",2014,101,"Un antiguo asesino vuelve al mundo criminal en busca de justicia."));
        movies.add(new Movie("M009","Toy Story","Animación,Familia,Comedia",1995,81,"Los juguetes de un niño cobran vida cuando nadie los observa."));
        movies.add(new Movie("M010","El gran hotel Budapest","Comedia,Aventura",2014,99,"Un conserje y su joven asistente viven una aventura llena de misterio."));
        movies.add(new Movie("M011","Duna","Ciencia ficción,Aventura,Drama",2021,155,"Un joven heredero llega a un planeta desértico clave para el destino de la galaxia."));
        movies.add(new Movie("M012","Knives Out","Misterio,Comedia,Crimen",2019,130,"Un detective investiga la muerte de un reconocido escritor."));
        movies.add(new Movie("M013","Spider-Man: Un nuevo universo","Animación,Acción,Aventura",2018,117,"Un adolescente descubre sus poderes y conoce versiones alternativas de Spider-Man."));
        movies.add(new Movie("M014","El silencio de los inocentes","Suspenso,Crimen,Drama",1991,118,"Una agente del FBI busca la ayuda de un preso brillante para resolver un caso."));
        movies.add(new Movie("M015","Soul","Animación,Fantasía,Drama",2020,100,"Un músico se pregunta qué hace que una vida tenga significado."));
        movies.add(new Movie("M016","Gladiador","Acción,Drama,Aventura",2000,155,"Un general romano busca justicia después de perderlo todo."));
        movies.add(new Movie("M017","Misión rescate","Ciencia ficción,Aventura,Drama",2015,144,"Un astronauta debe sobrevivir solo en Marte mientras la Tierra organiza su rescate."));
        movies.add(new Movie("M018","La La Land","Romance,Drama,Musical",2016,128,"Una actriz y un músico persiguen sus sueños en Los Ángeles."));
        movies.add(new Movie("M019","Shrek","Animación,Comedia,Fantasía",2001,90,"Un ogro emprende una aventura para recuperar la tranquilidad de su pantano."));
        movies.add(new Movie("M020","El menú","Suspenso,Comedia,Drama",2022,107,"Una cena exclusiva se convierte en una experiencia inquietante."));

        long now=System.currentTimeMillis();
        addSeedRatings("U002", new int[][]{{1,5},{2,5},{7,4},{11,5},{17,4},{4,2},{14,2},{5,3},{3,4},{6,4},{13,4}} , now);
        addSeedRatings("U003", new int[][]{{5,5},{8,5},{16,5},{1,4},{13,5},{2,3},{4,3},{14,4},{10,4},{12,3}} , now);
        addSeedRatings("U004", new int[][]{{3,5},{6,5},{9,5},{15,5},{19,5},{13,4},{18,4},{5,2},{8,2},{1,3}} , now);
        addSeedRatings("U005", new int[][]{{4,5},{12,5},{14,5},{20,5},{10,4},{18,4},{2,3},{7,3},{6,2},{9,3}} , now);
        watches.add(new Watch("U002","M001",now-86400000L*6));
        watches.add(new Watch("U002","M002",now-86400000L*4));
        watches.add(new Watch("U003","M005",now-86400000L*3));
        watches.add(new Watch("U004","M006",now-86400000L*2));
        watches.add(new Watch("U005","M012",now-86400000L));
    }

    private void addSeedRatings(String userId, int[][] values, long now) {
        for (int[] item : values) ratings.add(new Rating(userId, String.format("M%03d", item[0]), item[1], now-86400000L*(item[0]%12+1)));
    }

    private void loadUsers(Path p) throws IOException {
        users.clear();
        for (String line: Files.readAllLines(p, StandardCharsets.UTF_8)) {
            String[] a=line.split("\\|",-1); if (a.length<5) continue;
            users.add(new User(dec(a[0]),dec(a[1]),dec(a[2]),dec(a[3]),dec(a[4])));
        }
    }
    private void loadMovies(Path p) throws IOException {
        movies.clear();
        for (String line: Files.readAllLines(p, StandardCharsets.UTF_8)) {
            String[] a=line.split("\\|",-1); if (a.length<6) continue;
            movies.add(new Movie(dec(a[0]),dec(a[1]),dec(a[2]),Integer.parseInt(dec(a[3])),Integer.parseInt(dec(a[4])),dec(a[5])));
        }
    }
    private void loadRatings(Path p) throws IOException {
        ratings.clear();
        for (String line: Files.readAllLines(p, StandardCharsets.UTF_8)) {
            String[] a=line.split("\\|",-1); if (a.length<4) continue;
            ratings.add(new Rating(dec(a[0]),dec(a[1]),Integer.parseInt(dec(a[2])),Long.parseLong(dec(a[3]))));
        }
    }
    private void loadWatches(Path p) throws IOException {
        watches.clear();
        for (String line: Files.readAllLines(p, StandardCharsets.UTF_8)) {
            String[] a=line.split("\\|",-1); if (a.length<3) continue;
            watches.add(new Watch(dec(a[0]),dec(a[1]),Long.parseLong(dec(a[2]))));
        }
    }

    synchronized void saveAll() throws IOException {
        List<String> rows=new ArrayList<String>();
        for (User x: users) rows.add(enc(x.id)+"|"+enc(x.fullName)+"|"+enc(x.username)+"|"+enc(x.passwordHash)+"|"+enc(x.role));
        Files.write(dataDir.resolve("users.csv"),rows,StandardCharsets.UTF_8);
        rows.clear();
        for (Movie x: movies) rows.add(enc(x.id)+"|"+enc(x.title)+"|"+enc(x.genres)+"|"+enc(String.valueOf(x.year))+"|"+enc(String.valueOf(x.duration))+"|"+enc(x.description));
        Files.write(dataDir.resolve("movies.csv"),rows,StandardCharsets.UTF_8);
        rows.clear();
        for (Rating x: ratings) rows.add(enc(x.userId)+"|"+enc(x.movieId)+"|"+enc(String.valueOf(x.value))+"|"+enc(String.valueOf(x.createdAt)));
        Files.write(dataDir.resolve("ratings.csv"),rows,StandardCharsets.UTF_8);
        rows.clear();
        for (Watch x: watches) rows.add(enc(x.userId)+"|"+enc(x.movieId)+"|"+enc(String.valueOf(x.watchedAt)));
        Files.write(dataDir.resolve("history.csv"),rows,StandardCharsets.UTF_8);
    }

    synchronized User userByUsername(String username) {
        for (User u:users) if (u.username.equalsIgnoreCase(username)) return u;
        return null;
    }
    synchronized User userById(String id) {
        for (User u:users) if (u.id.equals(id)) return u;
        return null;
    }
    synchronized Movie movieById(String id) {
        for (Movie m:movies) if (m.id.equals(id)) return m;
        return null;
    }
    synchronized Rating ratingFor(String userId, String movieId) {
        for (Rating r:ratings) if (r.userId.equals(userId) && r.movieId.equals(movieId)) return r;
        return null;
    }
    synchronized String nextMovieId() { return nextId("M", movies); }
    synchronized String nextUserId() { return nextUserIdValue(); }
    private String nextUserIdValue() {
        int max=0; for (User u:users) try { max=Math.max(max,Integer.parseInt(u.id.substring(1))); } catch(Exception ignored) {}
        return String.format("U%03d",max+1);
    }
    private String nextId(String prefix, List<Movie> list) {
        int max=0; for (Movie m:list) try { max=Math.max(max,Integer.parseInt(m.id.substring(1))); } catch(Exception ignored) {}
        return String.format("%s%03d",prefix,max+1);
    }

    static String hash(String id, String password) {
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            byte[] bytes=md.digest((id+":"+password).getBytes(StandardCharsets.UTF_8));
            StringBuilder b=new StringBuilder(); for(byte x:bytes) b.append(String.format("%02x",x));
            return b.toString();
        } catch(NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private static String enc(String s) { return Base64.getUrlEncoder().withoutPadding().encodeToString((s==null?"":s).getBytes(StandardCharsets.UTF_8)); }
    private static String dec(String s) { return new String(Base64.getUrlDecoder().decode(s),StandardCharsets.UTF_8); }
}
