package com.oddlabs.tt.landscape;

import org.jspecify.annotations.NonNull;

public final class TreeLeaf extends AbstractTreeGroup {
    private TreeSupply @NonNull [] infos = new TreeSupply[0];
    private int state_version;
    /** The renderer's own cache of this leaf (opaque here; never read by the game). */
    public Object render_cache;

    public TreeLeaf(AbstractTreeGroup parent) {
        super(parent);
    }

    void insertTree(TreeSupply tree) {
        TreeSupply[] new_infos = new TreeSupply[infos.length + 1];
        System.arraycopy(infos, 0, new_infos, 0, infos.length);
        new_infos[new_infos.length - 1] = tree;
        infos = new_infos;
    }

    void takeOut(TreeSupply tree) {
        TreeSupply[] new_infos = new TreeSupply[infos.length - 1];
        int j = 0;
        for (TreeSupply info : infos) {
            if (info != tree)
                new_infos[j++] = info;
        }
        infos = new_infos;
    }

    @Override
    protected boolean initBounds() {
        if (infos.length != 0) {
            TreeSupply info = infos[0];
            info.initBounds();
            setBounds(info);
            for (int i = 1; i < infos.length; i++) {
                info = infos[i];
                info.initBounds();
                checkBounds(info);
            }
            super.initBounds();
            return true;
        }
        return false;
    }

    @Override
    public void visit(@NonNull TreeNodeVisitor visitor) {
        visitor.visitLeaf(this);
    }

    /** Counts the changes of its trees' standing / falling / hidden state (renderers cache by it). */
    public int getStateVersion() {
        return state_version;
    }

    void treeStateChanged() {
        state_version++;
    }

    /** The trees of this leaf. A new array whenever one is added or taken out (renderers cache by it). */
    public TreeSupply @NonNull [] getTrees() {
        return infos;
    }

    public void visitTrees(@NonNull TreeNodeVisitor visitor) {
        for (TreeSupply info : infos) {
            visitor.visitTree(info);
        }
    }
}
