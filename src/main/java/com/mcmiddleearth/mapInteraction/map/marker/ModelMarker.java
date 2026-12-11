package com.mcmiddleearth.mapInteraction.map.marker;

import com.mcmiddleearth.mapInteraction.map.Transformation;
import com.ticxo.modelengine.api.ModelEngineAPI;
import com.ticxo.modelengine.api.model.ActiveModel;
import com.ticxo.modelengine.api.model.ModeledEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import java.util.function.Consumer;

public class ModelMarker implements Marker {

    Interaction entity;
    ModeledEntity animationEntity;
    ActiveModel animationModel;
    Consumer<Player> handler;

    public ModelMarker(Interaction entity, String model, Transformation.Rotation rotation, Consumer<Player> handler) {
        this.entity = entity.getWorld().spawn(entity.getLocation(), Interaction.class,
                spawned -> spawned.setPersistent(false));
        this.entity.setInteractionWidth(entity.getInteractionWidth());
        this.entity.setInteractionHeight(entity.getInteractionHeight());
        switch(rotation) {
            case LEFT_90 -> this.entity.setRotation(-90,0);
            case RIGHT_90 -> this.entity.setRotation(90,0);
            case TURN_180 -> this.entity.setRotation(180,0);
        }

        try {
            animationEntity = ModelEngineAPI.createModeledEntity(this.entity);
            animationModel = ModelEngineAPI.createActiveModel(ModelEngineAPI.getBlueprint(model));
            animationEntity.addModel(animationModel, true);
        } catch (RuntimeException e) {
            // The map cannot remove what it never got back: remove it here, then let the map clean up.
            if (animationEntity != null) {
                animationEntity.markRemoved();
            }
            this.entity.remove();
            throw e;
        }

        this.entity.setGlowing(true);
        this.entity.setVisibleByDefault(false);
        this.handler = handler;
    }

    @Override
    public Entity getEntity() {
        return entity;
    }

    @Override
    public void handleInteract(Player player) {
        if(handler!=null) {
            handler.accept(player);
        }
    }

    public void open() {
        animationModel.getAnimationHandler().forceStopAllAnimations();
        animationModel.getAnimationHandler().playAnimation("open", 0, 2, 1, true);
    }

    public void close() {
        animationModel.getAnimationHandler().forceStopAllAnimations();
        animationModel.getAnimationHandler().playAnimation("idle", 0, 2, 1, true);
    }

    public void remove() {
        animationEntity.markRemoved();
        entity.remove();
    }
}
