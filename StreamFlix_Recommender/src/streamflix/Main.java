package streamflix;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

import streamflix.Models.Movie;
import streamflix.Models.Rating;
import streamflix.Models.User;
import streamflix.Models.Watch;

public class Main {
    private static final int PORT = Integer.getInteger("streamflix.port", 8080);
    private static final Map<String, User> SESSIONS = new HashMap<String, User>();
    private static DataStore store;
    private static Recommender recommender;

    public static void main(String[] args) throws Exception {
        store = new DataStore();
        recommender = new Recommender(store);
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", Main::handle);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        System.out.println("StreamFlix iniciado en http://localhost:"+PORT);
        System.out.println("Demo user: ana / demo123 (local demonstration account).");
    }

    private static void handle(HttpExchange ex) throws IOException {
        try {
            String path=ex.getRequestURI().getPath();
            if(path.startsWith("/api/")) handleApi(ex,path);
            else serveStatic(ex,path);
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(ex,500,error("Error interno: "+safeMessage(e)));
        } finally {
            ex.close();
        }
    }

    private static void handleApi(HttpExchange ex,String path) throws IOException {
        String method=ex.getRequestMethod().toUpperCase(Locale.ROOT);
        if("/api/health".equals(path) && "GET".equals(method)) { sendJson(ex,200,map("status","ok","app","StreamFlix Java Recommender")); return; }
        if("/api/login".equals(path) && "POST".equals(method)) {
            Map<String,String> f=form(ex);
            String username=value(f,"username"), password=value(f,"password");
            User u=store.userByUsername(username);
            if(u==null || !u.passwordHash.equals(DataStore.hash(u.id,password))) { sendJson(ex,401,error("Usuario o contraseña incorrectos.")); return; }
            String token=UUID.randomUUID().toString();
            synchronized(SESSIONS) { SESSIONS.put(token,u); }
            sendJson(ex,200,map("token",token,"user",publicUser(u),"message","Bienvenido a StreamFlix")); return;
        }
        String auth=ex.getRequestHeaders().getFirst("Authorization");
        User current=sessionUser(auth);
        if(current==null) { sendJson(ex,401,error("Sesión no válida o expirada. Inicia sesión nuevamente.")); return; }

        if("/api/logout".equals(path) && "POST".equals(method)) {
            if(auth!=null && auth.startsWith("Bearer ")) synchronized(SESSIONS) { SESSIONS.remove(auth.substring(7).trim()); }
            sendJson(ex,200,map("message","Sesión cerrada.")); return;
        }
        if("/api/me".equals(path) && "GET".equals(method)) { sendJson(ex,200,publicUser(current)); return; }
        if("/api/movies".equals(path) && "GET".equals(method)) {
            List<Map<String,Object>> result=new ArrayList<Map<String,Object>>();
            synchronized(store) { for(Movie m:store.movies) result.add(recommender.movieMap(m)); }
            sendJson(ex,200,result); return;
        }
        if("/api/recommendations".equals(path) && "GET".equals(method)) {
            int limit=parseInt(query(ex,"limit"),12); sendJson(ex,200,recommender.recommend(current.id,limit)); return;
        }
        if("/api/history".equals(path) && "GET".equals(method)) {
            List<Watch> records=new ArrayList<Watch>(); synchronized(store) { for(Watch w:store.watches) if(w.userId.equals(current.id)) records.add(w); }
            Collections.sort(records,new Comparator<Watch>() { public int compare(Watch a,Watch b) { return Long.compare(b.watchedAt,a.watchedAt); } });
            List<Map<String,Object>> result=new ArrayList<Map<String,Object>>();
            for(Watch w:records) { Movie m=store.movieById(w.movieId); if(m!=null) { Map<String,Object> row=recommender.movieMap(m); row.put("watchedAt",iso(w.watchedAt)); result.add(row); } }
            sendJson(ex,200,result); return;
        }
        if("/api/dashboard".equals(path) && "GET".equals(method)) {
            int rated=0,watched=0; double avg=0;
            synchronized(store) {
                for(Rating r:store.ratings) if(r.userId.equals(current.id)) { rated++; avg+=r.value; }
                for(Watch w:store.watches) if(w.userId.equals(current.id)) watched++;
            }
            sendJson(ex,200,map("ratedMovies",rated,"watchedMovies",watched,"averageRating",rated==0?0:Math.round(avg/rated*100.0)/100.0)); return;
        }
        if("/api/ratings".equals(path) && "POST".equals(method)) {
            Map<String,String> f=form(ex); String movieId=value(f,"movieId"); int rating=parseInt(value(f,"rating"),0);
            if(store.movieById(movieId)==null) { sendJson(ex,404,error("Película no encontrada.")); return; }
            if(rating<1 || rating>5) { sendJson(ex,400,error("La calificación debe estar entre 1 y 5.")); return; }
            synchronized(store) {
                Rating existing=store.ratingFor(current.id,movieId);
                if(existing==null) store.ratings.add(new Rating(current.id,movieId,rating,System.currentTimeMillis()));
                else { existing.value=rating; existing.createdAt=System.currentTimeMillis(); }
                store.saveAll();
            }
            sendJson(ex,200,map("message","Tu calificación fue guardada.","rating",rating)); return;
        }
        if("/api/watch".equals(path) && "POST".equals(method)) {
            Map<String,String> f=form(ex); String movieId=value(f,"movieId");
            if(store.movieById(movieId)==null) { sendJson(ex,404,error("Película no encontrada.")); return; }
            synchronized(store) { store.watches.add(new Watch(current.id,movieId,System.currentTimeMillis())); store.saveAll(); }
            sendJson(ex,200,map("message","Película agregada a tu historial.")); return;
        }
        if("/api/insights".equals(path) && "GET".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            sendJson(ex,200,recommender.modelInsights()); return;
        }
        if("/api/admin/stats".equals(path) && "GET".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            int totalUsers=0; for(User u:store.users) if(!isAdmin(u)) totalUsers++;
            double avg=0; for(Rating r:store.ratings) avg+=r.value;
            sendJson(ex,200,map("users",totalUsers,"movies",store.movies.size(),"ratings",store.ratings.size(),"views",store.watches.size(),"averageRating",store.ratings.isEmpty()?0:Math.round(avg/store.ratings.size()*100.0)/100.0)); return;
        }
        if("/api/admin/users".equals(path) && "GET".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            List<Map<String,Object>> result=new ArrayList<Map<String,Object>>();
            for(User u:store.users) result.add(publicUser(u)); sendJson(ex,200,result); return;
        }

        if("/api/admin/movies/save".equals(path) && "POST".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            Map<String,String> f=form(ex); String id=value(f,"id"), title=value(f,"title"), genres=value(f,"genres"), desc=value(f,"description");
            int year=parseInt(value(f,"year"),0), duration=parseInt(value(f,"duration"),0);
            if(title.trim().isEmpty() || genres.trim().isEmpty() || year<1888 || year>2100 || duration<1 || duration>600) { sendJson(ex,400,error("Completa título, géneros, año válido y duración entre 1 y 600 minutos.")); return; }
            synchronized(store) {
                Movie movie=id.isEmpty()?null:store.movieById(id);
                if(movie==null) { movie=new Movie(store.nextMovieId(),title.trim(),genres.trim(),year,duration,desc.trim()); store.movies.add(movie); }
                else { movie.title=title.trim(); movie.genres=genres.trim(); movie.year=year; movie.duration=duration; movie.description=desc.trim(); }
                store.saveAll(); sendJson(ex,200,map("message","Película guardada correctamente.","movie",recommender.movieMap(movie)));
            }
            return;
        }
        if("/api/admin/movies/delete".equals(path) && "POST".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            String id=value(form(ex),"id");
            synchronized(store) { store.movies.removeIf(m->m.id.equals(id)); store.ratings.removeIf(r->r.movieId.equals(id)); store.watches.removeIf(w->w.movieId.equals(id)); store.saveAll(); }
            sendJson(ex,200,map("message","Película y registros asociados eliminados.")); return;
        }
        if("/api/admin/users/save".equals(path) && "POST".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            Map<String,String> f=form(ex); String id=value(f,"id"), name=value(f,"fullName").trim(), username=value(f,"username").trim(), password=value(f,"password");
            if(name.isEmpty() || username.isEmpty()) { sendJson(ex,400,error("Nombre y usuario son obligatorios.")); return; }
            synchronized(store) {
                User existing=id.isEmpty()?null:store.userById(id);
                for(User u:store.users) if(!u.id.equals(id) && u.username.equalsIgnoreCase(username)) { sendJson(ex,400,error("Ese nombre de usuario ya existe.")); return; }
                if(existing==null) {
                    if(password.length()<6) { sendJson(ex,400,error("La contraseña debe tener al menos 6 caracteres.")); return; }
                    String newId=store.nextUserId(); store.users.add(new User(newId,name,username,DataStore.hash(newId,password),"USER"));
                } else {
                    if(isAdmin(existing)) { sendJson(ex,400,error("La cuenta administradora principal no se puede modificar desde este panel.")); return; }
                    existing.fullName=name; existing.username=username;
                    if(!password.isEmpty()) { if(password.length()<6) { sendJson(ex,400,error("La contraseña debe tener al menos 6 caracteres.")); return; } existing.passwordHash=DataStore.hash(existing.id,password); }
                }
                store.saveAll();
            }
            sendJson(ex,200,map("message","Usuario guardado correctamente.")); return;
        }
        if("/api/admin/users/delete".equals(path) && "POST".equals(method)) {
            if(!isAdmin(current)) { sendJson(ex,403,error("Se requiere rol administrador.")); return; }
            String id=value(form(ex),"id");
            User target=store.userById(id);
            if(target==null || isAdmin(target)) { sendJson(ex,400,error("No se puede eliminar esa cuenta.")); return; }
            synchronized(store) { store.users.remove(target); store.ratings.removeIf(r->r.userId.equals(id)); store.watches.removeIf(w->w.userId.equals(id)); store.saveAll(); }
            sendJson(ex,200,map("message","Usuario eliminado.")); return;
        }
        sendJson(ex,404,error("Ruta API no encontrada."));
    }

    private static void serveStatic(HttpExchange ex,String requestPath) throws IOException {
        String path=requestPath.equals("/")?"/index.html":requestPath;
        Path root=Paths.get("public").toAbsolutePath().normalize();
        Path file=root.resolve(path.substring(1)).normalize();
        if(!file.startsWith(root) || !Files.exists(file) || Files.isDirectory(file)) { sendText(ex,404,"No encontrado"); return; }
        byte[] bytes=Files.readAllBytes(file);
        String name=file.getFileName().toString();
        String type="application/octet-stream";
        if(name.endsWith(".html")) type="text/html; charset=utf-8";
        else if(name.endsWith(".css")) type="text/css; charset=utf-8";
        else if(name.endsWith(".js")) type="application/javascript; charset=utf-8";
        else if(name.endsWith(".svg")) type="image/svg+xml";
        Headers h=ex.getResponseHeaders(); h.set("Content-Type",type); h.set("Cache-Control","no-cache");
        if ("HEAD".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(200, -1);
            return;
        }
        ex.sendResponseHeaders(200,bytes.length); ex.getResponseBody().write(bytes);
    }

    private static User sessionUser(String authorization) {
        if(authorization==null || !authorization.startsWith("Bearer ")) return null;
        synchronized(SESSIONS) { return SESSIONS.get(authorization.substring(7).trim()); }
    }
    private static boolean isAdmin(User u) { return "ADMIN".equals(u.role); }
    private static Map<String,Object> publicUser(User u) { return map("id",u.id,"fullName",u.fullName,"username",u.username,"role",u.role); }
    private static Map<String,Object> error(String message) { return map("error",message); }
    private static Map<String,Object> map(Object... pairs) {
        Map<String,Object> m=new LinkedHashMap<String,Object>();
        for(int i=0;i+1<pairs.length;i+=2) m.put(String.valueOf(pairs[i]),pairs[i+1]);
        return m;
    }
    private static String value(Map<String,String> f,String key) { String v=f.get(key); return v==null?"":v; }
    private static int parseInt(String v,int fallback) { try { return Integer.parseInt(v); } catch(Exception e) { return fallback; } }
    private static String query(HttpExchange ex,String key) {
        String q=ex.getRequestURI().getRawQuery(); if(q==null) return "";
        for(String part:q.split("&")) { String[] kv=part.split("=",2); if(kv.length>0 && decode(kv[0]).equals(key)) return kv.length>1?decode(kv[1]):""; }
        return "";
    }
    private static Map<String,String> form(HttpExchange ex) throws IOException {
        String body=readBody(ex.getRequestBody()); Map<String,String> result=new HashMap<String,String>();
        if(body.isEmpty()) return result;
        for(String part:body.split("&")) { String[] kv=part.split("=",2); String k=decode(kv[0]); String v=kv.length>1?decode(kv[1]):""; result.put(k,v); }
        return result;
    }
    private static String readBody(InputStream in) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[4096]; int n;
        while((n=in.read(buffer))!=-1) out.write(buffer,0,n);
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    private static String decode(String s) { try { return URLDecoder.decode(s,"UTF-8"); } catch(Exception e) { return s; } }
    private static String iso(long time) {
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX"); f.setTimeZone(TimeZone.getDefault()); return f.format(new Date(time));
    }
    private static String safeMessage(Exception e) { return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage(); }
    private static void sendJson(HttpExchange ex,int status,Object payload) throws IOException { sendBytes(ex,status,"application/json; charset=utf-8",Json.stringify(payload).getBytes(StandardCharsets.UTF_8)); }
    private static void sendText(HttpExchange ex,int status,String text) throws IOException { sendBytes(ex,status,"text/plain; charset=utf-8",text.getBytes(StandardCharsets.UTF_8)); }
    private static void sendBytes(HttpExchange ex,int status,String contentType,byte[] data) throws IOException {
        Headers h=ex.getResponseHeaders(); h.set("Content-Type",contentType); h.set("Cache-Control","no-store"); h.set("X-Content-Type-Options","nosniff");
        ex.sendResponseHeaders(status,data.length); ex.getResponseBody().write(data);
    }
}
