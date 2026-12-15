package id.dovefee.trebuchetplus;

public class LockTile extends BaseActionTile {

    @Override
    void doAction() {
        ActionService.lockScreen();
    }
}
