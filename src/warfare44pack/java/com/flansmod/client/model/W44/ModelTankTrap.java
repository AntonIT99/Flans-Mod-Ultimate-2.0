package com.flansmod.client.model.W44;

import com.flansmod.client.model.ModelProp;
import com.flansmod.client.tmt.ModelRendererTurbo;

public class ModelTankTrap extends ModelProp {
   int textureX = 64;
   int textureY = 32;

   public ModelTankTrap() {
      propModel = new ModelRendererTurbo[1];
      propModel[0] = new ModelRendererTurbo(this, 0, 0, textureX, textureY);
      propModel[0].addShapeBox(0.0F, 0.0F, 0.0F, 15, 17, 15, 0.0F, -4.5F, 3.0F, -4.4F, -4.0F, 2.7F, -4.5F, -4.5F, 3.2F, -4.5F, -4.1F, 2.9F, -4.2F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
      propModel[0].setRotationPoint(-7.5F, -16.75F, -7.5F);
      propModel[0].rotateAngleY = 0.01745329F;
      propModel[0].rotateAngleZ = -0.01745329F;
      flipAll();
   }
}
