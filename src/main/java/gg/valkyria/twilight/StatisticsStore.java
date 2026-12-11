package gg.valkyria.twilight;

import java.sql.*;
import java.util.*;
import java.nio.file.Path;
import java.util.concurrent.*;
import java.util.logging.Logger;

/** Single writer, transactional increments of both seasonal and lifetime counters. */
final class StatisticsStore implements AutoCloseable {
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"Twilight-SQLite");t.setDaemon(true);return t;});
    private final Logger log;
    private Connection db;
    private volatile boolean ready;
    record Row(UUID player,String name,String metric,long value){}
    StatisticsStore(Path path,Logger log){
        this.log=log;
        try{
            worker.submit(()->{
                Class.forName("org.sqlite.JDBC");
                db=DriverManager.getConnection("jdbc:sqlite:"+path.toAbsolutePath());
                try(Statement s=db.createStatement()){
                    s.execute("PRAGMA journal_mode=WAL");
                    s.execute("PRAGMA busy_timeout=5000");
                    s.execute("CREATE TABLE IF NOT EXISTS stats (scope TEXT NOT NULL, player TEXT NOT NULL, name TEXT NOT NULL, metric TEXT NOT NULL, value INTEGER NOT NULL, PRIMARY KEY(scope,player,metric))");
                    s.execute("CREATE INDEX IF NOT EXISTS stats_top ON stats(scope,metric,value DESC)");
                    s.execute("CREATE TABLE IF NOT EXISTS season_resets (season_id TEXT PRIMARY KEY)");
                }
                ready=true;return null;
            }).get(15,TimeUnit.SECONDS);
        }catch(Exception e){worker.shutdownNow();throw new IllegalStateException("Unable to open Twilight statistics",e);}
    }
    boolean ready(){return ready;}
    CompletableFuture<Void> flush(){return submit(()->null);}
    void increment(UUID id,String name,Map<String,Long> values){
        if(!ready||values.isEmpty())return;
        Map<String,Long> snapshot=Map.copyOf(values);
        submit(()->{
            db.setAutoCommit(false);
            try(PreparedStatement s=db.prepareStatement("INSERT INTO stats(scope,player,name,metric,value) VALUES(?,?,?,?,?) ON CONFLICT(scope,player,metric) DO UPDATE SET name=excluded.name,value=stats.value+excluded.value")){
                for(String scope:List.of("season","lifetime"))for(var entry:snapshot.entrySet()){
                    if(entry.getValue()<=0)continue;
                    s.setString(1,scope);s.setString(2,id.toString());s.setString(3,name);s.setString(4,entry.getKey());s.setLong(5,entry.getValue());s.addBatch();
                }
                s.executeBatch();db.commit();
            }catch(SQLException e){db.rollback();throw e;}finally{db.setAutoCommit(true);}
            return null;
        });
    }
    CompletableFuture<List<Row>> player(UUID player,String scope){
        return submit(()->{
            var rows=new ArrayList<Row>();
            try(PreparedStatement s=db.prepareStatement("SELECT player,name,metric,value FROM stats WHERE scope=? AND player=? ORDER BY metric")){
                s.setString(1,scope);s.setString(2,player.toString());try(ResultSet r=s.executeQuery()){while(r.next())rows.add(row(r));}
            }return List.copyOf(rows);
        });
    }
    CompletableFuture<List<Row>> top(String scope,String metric,int limit){
        return submit(()->{
            var rows=new ArrayList<Row>();
            try(PreparedStatement s=db.prepareStatement("SELECT player,name,metric,value FROM stats WHERE scope=? AND metric=? ORDER BY value DESC,player LIMIT ?")){
                s.setString(1,scope);s.setString(2,metric);s.setInt(3,Math.max(1,Math.min(100,limit)));
                try(ResultSet r=s.executeQuery()){while(r.next())rows.add(row(r));}
            }return List.copyOf(rows);
        });
    }
    CompletableFuture<Void> resetSeason(String id){
        if(id==null||id.isBlank())throw new IllegalArgumentException("Missing season ID");
        return submit(()->{
            db.setAutoCommit(false);
            try(PreparedStatement marker=db.prepareStatement("INSERT OR IGNORE INTO season_resets(season_id) VALUES(?)")){
                marker.setString(1,id);
                if(marker.executeUpdate()==1)try(PreparedStatement s=db.prepareStatement("DELETE FROM stats WHERE scope='season'")){s.executeUpdate();}
                db.commit();
            }catch(SQLException e){db.rollback();throw e;}finally{db.setAutoCommit(true);}
            return null;
        });
    }
    private Row row(ResultSet r)throws SQLException{return new Row(UUID.fromString(r.getString(1)),r.getString(2),r.getString(3),r.getLong(4));}
    private <T> CompletableFuture<T> submit(Callable<T> task){
        var result=new CompletableFuture<T>();
        if(!ready){result.completeExceptionally(new IllegalStateException("Statistics unavailable"));return result;}
        try{worker.execute(()->{try{result.complete(task.call());}catch(Exception e){log.severe("Twilight statistics: "+e);result.completeExceptionally(e);}});}
        catch(RejectedExecutionException e){result.completeExceptionally(e);}
        return result;
    }
    @Override public void close(){
        ready=false;
        try{worker.submit(()->{if(db!=null)db.close();return null;});worker.shutdown();if(!worker.awaitTermination(10,TimeUnit.SECONDS)){log.warning("Statistics shutdown timed out");worker.shutdownNow();}}
        catch(InterruptedException e){Thread.currentThread().interrupt();worker.shutdownNow();}
    }
}
