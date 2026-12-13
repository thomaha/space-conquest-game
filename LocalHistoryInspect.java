import java.nio.file.Path;
import com.intellij.history.core.PersistentChangeListStorage;
import com.intellij.history.core.changes.ChangeSet;
import kotlin.jvm.functions.Function0;
public class LocalHistoryInspect {
  public static void main(String[] args) throws Exception {
    Path dir=Path.of(args[0]);
    Function0<Boolean> cache=()->false;
    Function0<Long> time=()->System.currentTimeMillis();
    var storage=new PersistentChangeListStorage(dir,cache,time,true);
    var it=storage.iterate();
    while(it.hasNext()){
      ChangeSet c=it.next();
      var paths=c.getAffectedPaths();
      if(paths.stream().anyMatch(p->p.endsWith("technologies.json"))){
        System.out.println("CHANGE id="+c.getId()+" ts="+c.getTimestamp()+" label="+c.getLabel()+" paths="+paths);
        for(var change:c.getChanges())System.out.println("  "+change.getClass().getName()+" "+change);
      }
    }
    storage.close(false);
  }
}
