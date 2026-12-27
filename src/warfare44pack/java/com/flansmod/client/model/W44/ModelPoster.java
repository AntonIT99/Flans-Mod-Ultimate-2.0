package com.flansmod.client.model.W44;

import com.flansmod.client.model.ModelProp;
import com.flansmod.client.tmt.ModelRendererTurbo;

public class ModelPoster extends ModelProp {
   int textureX = 256;
   int textureY = 256;

   public ModelPoster() {
      propModel = new ModelRendererTurbo[1];
      propModel[0] = new ModelRendererTurbo(this, 0, 0, textureX, textureY);
      propModel[0].addShapeBox(0.1F, 0.0F, 0.0F, 1, 145, 100, 0.0F, 0.0F, 0.0F, -44.5F, -0.8F, 0.0F, -44.5F, -0.8F, 0.0F, -44.5F, 0.0F, 0.0F, -44.5F, 0.0F, -129.0F, -44.5F, -0.8F, -129.0F, -44.5F, -0.8F, -129.0F, -44.5F, 0.0F, -129.0F, -44.5F);
      propModel[0].setRotationPoint(0.0F, -16.0F, -50.0F);
      propModel[0].rotateAngleZ = -0.00436332F;
      flipAll();
   }
}
